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

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Program;
import dev.cornea.glcore.gl.LegacyShaderUpgrader;
import org.lwjgl.opengl.GL20;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Upgrades legacy {@code #version 110} GLSL shader sources to {@code #version 410 core}
 * before compilation in OpenGL 4.1 Core.
 */
@Mixin(Program.class)
public abstract class ProgramMixin {
    @Redirect(
            method = "compileShader(Lcom/mojang/blaze3d/shaders/Program$Type;Ljava/lang/String;Ljava/io/InputStream;)Lcom/mojang/blaze3d/shaders/Program;",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/platform/GlStateManager;glShaderSource(ILjava/lang/CharSequence;)V"
            )
    )
    private static void cornea_upgradeShaderSource(int shaderId, CharSequence source) {
        int shaderType = GL20.glGetShaderi(shaderId, GL20.GL_SHADER_TYPE);
        String upgraded = LegacyShaderUpgrader.upgrade(source.toString(), shaderType);
        GlStateManager.glShaderSource(shaderId, upgraded);
    }
}
