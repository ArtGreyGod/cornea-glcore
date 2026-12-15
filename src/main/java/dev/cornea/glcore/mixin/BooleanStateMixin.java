/*
 * Cornea — OpenGL 4.1 Core emulation for Minecraft 1.16.1 Fabric
 * Copyright (C) 2026 Cornea contributors
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 */
package dev.cornea.glcore.mixin;

import dev.cornea.glcore.gl.GlCoreContext;
import dev.cornea.glcore.state.GlCoreState;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts {@code GlStateManager$BooleanState} toggles so legacy OpenGL capabilities
 * update {@link GlCoreState} instead of emitting removed {@code glEnable}/{@code glDisable} calls,
 * while Core capabilities re-sync cleanly across {@code _popAttributes()}.
 */
@Mixin(targets = "com.mojang.blaze3d.platform.GlStateManager$BooleanState")
public abstract class BooleanStateMixin {
    @Shadow
    @Final
    private int state;

    @Shadow
    private boolean enabled;

    @Unique
    private int cornea_lastPopGen = -1;

    @Inject(method = "setEnabled(Z)V", at = @At("HEAD"), cancellable = true)
    private void cornea_setEnabled(boolean enabled, CallbackInfo ci) {
        if (GlCoreState.isLegacyCapability(this.state)) {
            this.enabled = enabled;
            GlCoreContext.get().state().setLegacyCapability(this.state, enabled);
            ci.cancel();
            return;
        }

        int popGen = GlCoreContext.get().getAttribPopGeneration();
        if (popGen != this.cornea_lastPopGen || enabled != this.enabled) {
            this.cornea_lastPopGen = popGen;
            this.enabled = enabled;
            if (enabled) {
                GL11.glEnable(this.state);
            } else {
                GL11.glDisable(this.state);
            }
        }
        ci.cancel();
    }
}
