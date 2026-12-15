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

import dev.cornea.glcore.gl.CoreShaderManager;
import net.minecraft.client.renderer.EffectInstance;
import org.lwjgl.opengl.GL20;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Pins vanilla {@link EffectInstance} vertex attributes to Cornea's canonical attribute locations
 * before linking so post-processing passes align with {@link dev.cornea.glcore.gl.CoreDrawEngine}.
 */
@Mixin(EffectInstance.class)
public abstract class EffectInstanceMixin {
    @Shadow
    @Final
    private int programId;

    @Shadow
    @Final
    private List<String> attributeNames;

    @Inject(
            method = "<init>(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/lang/String;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/shaders/ProgramManager;linkProgram(Lcom/mojang/blaze3d/shaders/Effect;)V"
            )
    )
    private void cornea_bindCanonicalAttributeLocations(CallbackInfo ci) {
        GL20.glBindAttribLocation(this.programId, CoreShaderManager.ATTR_POSITION, "Position");
        if (this.attributeNames != null) {
            for (String attr : this.attributeNames) {
                if ("Color".equals(attr)) {
                    GL20.glBindAttribLocation(this.programId, CoreShaderManager.ATTR_COLOR, attr);
                } else if ("UV0".equals(attr)) {
                    GL20.glBindAttribLocation(this.programId, CoreShaderManager.ATTR_UV0, attr);
                } else if ("UV1".equals(attr)) {
                    GL20.glBindAttribLocation(this.programId, CoreShaderManager.ATTR_UV1, attr);
                } else if ("UV2".equals(attr)) {
                    GL20.glBindAttribLocation(this.programId, CoreShaderManager.ATTR_UV2, attr);
                } else if ("Normal".equals(attr)) {
                    GL20.glBindAttribLocation(this.programId, CoreShaderManager.ATTR_NORMAL, attr);
                }
            }
        }
    }
}
