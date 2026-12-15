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

import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.cornea.glcore.gl.GlCoreContext;
import dev.cornea.glcore.gl.VertexFormatOffsetsAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Redirects immediate tessellator vertex buffer flushes to {@link dev.cornea.glcore.gl.CoreDrawEngine}.
 */
@Mixin(BufferUploader.class)
public abstract class BufferUploaderMixin {
    @Inject(method = "_end(Ljava/nio/ByteBuffer;ILcom/mojang/blaze3d/vertex/VertexFormat;I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_end(ByteBuffer buffer, int mode, VertexFormat format, int vertexCount, CallbackInfo ci) {
        buffer.clear();
        if (vertexCount > 0) {
            GlCoreContext.get().drawEngine().drawImmediate(
                    buffer,
                    mode,
                    format,
                    ((VertexFormatOffsetsAccess) format).cornea_getOffsets(),
                    vertexCount);
        }
        ci.cancel();
    }
}
