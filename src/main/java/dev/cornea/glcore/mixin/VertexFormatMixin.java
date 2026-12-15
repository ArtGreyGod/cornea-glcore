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

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.cornea.glcore.gl.GlCoreContext;
import dev.cornea.glcore.gl.VertexFormatOffsetsAccess;
import it.unimi.dsi.fastutil.ints.IntList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Configures Core 4.1 VAO attribute pointers for persistent VBO draws ({@link com.mojang.blaze3d.vertex.VertexBuffer}).
 *
 * <p>Overwrites at a low priority so that other mods can still replace the format at {@code HEAD}, which Cornea does.
 */
@Mixin(value = VertexFormat.class, priority = 500)
public abstract class VertexFormatMixin implements VertexFormatOffsetsAccess {
    @Shadow
    @Final
    private IntList offsets;

    @Override
    public IntList cornea_getOffsets() {
        return this.offsets;
    }

    /**
     * @author Cornea contributors
     * @reason Client-side vertex arrays don't exist in an OpenGL 4.1 core context; attributes go through a VAO.
     */
    @Overwrite
    public void setupBufferState(long offset) {
        if (!RenderSystem.isOnRenderThread()) {
            final long off = offset;
            final VertexFormat self = (VertexFormat) (Object) this;
            RenderSystem.recordRenderCall(() -> self.setupBufferState(off));
            return;
        }
        GlCoreContext.get().drawEngine().beginVertexBufferFormat(
                (VertexFormat) (Object) this, this.offsets, offset);
    }

    /**
     * @author Cornea contributors
     * @reason Client-side vertex arrays don't exist in an OpenGL 4.1 core context; attributes go through a VAO.
     */
    @Overwrite
    public void clearBufferState() {
        if (!RenderSystem.isOnRenderThread()) {
            final VertexFormat self = (VertexFormat) (Object) this;
            RenderSystem.recordRenderCall(self::clearBufferState);
            return;
        }
        GlCoreContext.get().drawEngine().endVertexBufferFormat();
    }
}
