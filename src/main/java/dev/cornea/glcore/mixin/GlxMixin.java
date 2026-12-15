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

import com.mojang.blaze3d.platform.GLX;
import dev.cornea.glcore.gl.GlCoreContext;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Clamps direct {@code GL11.glLineWidth} calls inside {@link GLX} to the Core 4.1 supported range.
 */
@Mixin(GLX.class)
public abstract class GlxMixin {
    @Redirect(
            method = "_renderCrosshair(IZZZ)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/lwjgl/opengl/GL11;glLineWidth(F)V",
                    remap = false
            )
    )
    private static void cornea_clampCrosshairLineWidth(float width) {
        GL11.glLineWidth(GlCoreContext.get().clampLineWidth(width));
    }
}
