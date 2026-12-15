/*
 * Cornea — OpenGL 4.1 Core emulation for Minecraft 1.16.1 Fabric
 * Copyright (C) 2026 Cornea contributors
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 */
package dev.cornea.glcore.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.cornea.glcore.state.GlCoreState;
import it.unimi.dsi.fastutil.ints.IntList;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Core 4.1 draw backend handling both immediate {@link com.mojang.blaze3d.vertex.BufferUploader}
 * vertex streams and persistent {@link com.mojang.blaze3d.vertex.VertexBuffer} VBOs.
 */
public final class CoreDrawEngine {
    private static final int GL_QUADS = 7;
    private static final int GL_POLYGON = 9;
    private static final int MAX_ATTRS = 16;
    /** Shader packs read {@code at_tangent} as a normalized vector; the other generic attributes are raw integers. */
    private static final int ATTR_AT_TANGENT = 13;

    private final GlCoreState state;
    private final QuadIndexBuffer quadIndexBuffer;
    private final CoreShaderManager shaderManager;

    private int streamVao;
    private int streamVbo;
    private int streamEnabledMask;

    private int vboVao;
    private int vboEnabledMask;
    private boolean vboVaoBound;
    private boolean streamVaoBound;

    public CoreDrawEngine(GlCoreState state, QuadIndexBuffer quadIndexBuffer, CoreShaderManager shaderManager) {
        this.state = state;
        this.quadIndexBuffer = quadIndexBuffer;
        this.shaderManager = shaderManager;
    }

    public void init() {
        if (streamVao == 0) {
            streamVao = GL30.glGenVertexArrays();
            streamVbo = GL15.glGenBuffers();
        }
        if (vboVao == 0) {
            vboVao = GL30.glGenVertexArrays();
        }
    }

    /**
     * Uploads {@code vertexCount} vertices described by {@code format} into the streaming VBO
     * and issues a Core 4.1 draw call, converting {@code GL_QUADS} and {@code GL_POLYGON}.
     */
    public void drawImmediate(ByteBuffer buffer, int mode, VertexFormat format, IntList offsets, int vertexCount) {
        if (vertexCount <= 0) {
            return;
        }
        int stride = format.getVertexSize();
        int byteSize = vertexCount * stride;
        long baseAddress = MemoryUtil.memAddress(buffer);
        ByteBuffer uploadSlice = MemoryUtil.memByteBuffer(baseAddress, byteSize);

        GL30.glBindVertexArray(streamVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, streamVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, uploadSlice, GL15.GL_STREAM_DRAW);

        streamEnabledMask = configureFormatAttributes(format, offsets, 0L, streamEnabledMask);

        // Go through GlStateManager like vanilla does, since other mods hook this call (Cornea selects programs there).
        // It ends up in drawBoundArrays.
        streamVaoBound = true;
        try {
            GlStateManager._drawArrays(mode, 0, vertexCount);
        } finally {
            streamVaoBound = false;
        }

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(0);
    }

    /**
     * Configures attribute pointers on {@code vboVao} for the currently bound {@code GL_ARRAY_BUFFER}.
     */
    public void beginVertexBufferFormat(VertexFormat format, IntList offsets, long offset) {
        GL30.glBindVertexArray(vboVao);
        vboVaoBound = true;
        vboEnabledMask = configureFormatAttributes(format, offsets, offset, vboEnabledMask);
    }

    public void endVertexBufferFormat() {
        if (vboVaoBound) {
            GL30.glBindVertexArray(0);
            vboVaoBound = false;
        }
    }

    /**
     * Draws from the currently active VAO / VBO setup (triggered via {@code GlStateManager._drawArrays}).
     */
    public void drawBoundArrays(int mode, int first, int count) {
        if (count <= 0) {
            return;
        }
        boolean anyBound = streamVaoBound || vboVaoBound;
        if (!anyBound) {
            GL30.glBindVertexArray(vboVao);
        }
        syncFallbackAttributes(streamVaoBound ? streamEnabledMask : vboVaoBound ? vboEnabledMask : 0);
        issueDraw(mode, first, count);
        if (!anyBound) {
            GL30.glBindVertexArray(0);
        }
    }

    private void issueDraw(int mode, int first, int count) {
        boolean usingExternalProgram = state.externalProgram != 0;
        if (!usingExternalProgram) {
            shaderManager.bindAndUpload(state);
        } else {
            GlCoreContext.get().onExternalProgramDraw();
        }

        if (mode == GL_QUADS) {
            int quadCount = count / 4;
            int totalQuadsNeeded = (first + count) / 4;
            if (quadCount > 0) {
                quadIndexBuffer.bindAndEnsureQuads(totalQuadsNeeded);
                long indexByteOffset = (first / 4L) * 6L * Integer.BYTES;
                GL11.glDrawElements(GlCoreContext.get().trianglesMode(), quadCount * 6, GL11.GL_UNSIGNED_INT, indexByteOffset);
            }
        } else if (mode == GL_POLYGON) {
            GL11.glDrawArrays(GL11.GL_TRIANGLE_FAN, first, count);
        } else {
            GL11.glDrawArrays(mode == GL11.GL_TRIANGLES ? GlCoreContext.get().trianglesMode() : mode, first, count);
        }

        if (!usingExternalProgram) {
            GL20.glUseProgram(0);
        }
        GlCoreContext.get().checkError("issueDraw");
    }

    private int configureFormatAttributes(VertexFormat format, IntList offsets, long baseOffset, int prevMask) {
        int stride = format.getVertexSize();
        List<VertexFormatElement> elements = format.getElements();
        int newMask = 0;

        for (int i = 0; i < elements.size(); i++) {
            VertexFormatElement element = elements.get(i);
            int attr = mapAttributeSlot(element);
            if (attr < 0) {
                continue;
            }
            int glType = element.getType().getGlType();
            int componentCount = element.getByteSize() / element.getType().getSize();
            boolean normalized = shouldNormalize(element, glType);
            long ptr = baseOffset + offsets.getInt(i);

            if ((prevMask & (1 << attr)) == 0) {
                GL20.glEnableVertexAttribArray(attr);
            }
            GL20.glVertexAttribPointer(attr, componentCount, glType, normalized, stride, ptr);
            newMask |= (1 << attr);
        }

        int toDisable = prevMask & ~newMask;
        for (int attr = 0; attr < MAX_ATTRS; attr++) {
            if ((toDisable & (1 << attr)) != 0) {
                GL20.glDisableVertexAttribArray(attr);
            }
        }
        return newMask;
    }

    private void syncFallbackAttributes(int enabledMask) {
        if ((enabledMask & (1 << CoreShaderManager.ATTR_COLOR)) == 0) {
            float[] c = state.currentColor;
            GL20.glVertexAttrib4f(CoreShaderManager.ATTR_COLOR, c[0], c[1], c[2], c[3]);
        }
        if ((enabledMask & (1 << CoreShaderManager.ATTR_UV0)) == 0) {
            float[] tc0 = state.currentTexCoords[0];
            GL20.glVertexAttrib4f(CoreShaderManager.ATTR_UV0, tc0[0], tc0[1], tc0[2], tc0[3]);
        }
        if ((enabledMask & (1 << CoreShaderManager.ATTR_UV1)) == 0) {
            float[] tc1 = state.currentTexCoords[1];
            GL20.glVertexAttrib2f(CoreShaderManager.ATTR_UV1, tc1[0], tc1[1]);
        }
        if ((enabledMask & (1 << CoreShaderManager.ATTR_UV2)) == 0) {
            float[] tc2 = state.currentTexCoords[2];
            GL20.glVertexAttrib2f(CoreShaderManager.ATTR_UV2, tc2[0], tc2[1]);
        }
        if ((enabledMask & (1 << CoreShaderManager.ATTR_NORMAL)) == 0) {
            float[] n = state.currentNormal;
            GL20.glVertexAttrib3f(CoreShaderManager.ATTR_NORMAL, n[0], n[1], n[2]);
        }
    }

    private static int mapAttributeSlot(VertexFormatElement element) {
        VertexFormatElement.Usage usage = element.getUsage();
        switch (usage) {
            case POSITION:
                return CoreShaderManager.ATTR_POSITION;
            case COLOR:
                return CoreShaderManager.ATTR_COLOR;
            case UV:
                int uvIdx = element.getIndex();
                if (uvIdx == 0) {
                    return CoreShaderManager.ATTR_UV0;
                }
                if (uvIdx == 1) {
                    return CoreShaderManager.ATTR_UV1;
                }
                if (uvIdx == 2) {
                    return CoreShaderManager.ATTR_UV2;
                }
                return -1;
            case NORMAL:
                return CoreShaderManager.ATTR_NORMAL;
            case GENERIC:
                // Generic elements name their attribute location directly (vanilla semantics).
                int location = element.getIndex();
                return location > CoreShaderManager.ATTR_NORMAL && location < MAX_ATTRS ? location : -1;
            case PADDING:
            default:
                return -1;
        }
    }

    private static boolean shouldNormalize(VertexFormatElement element, int glType) {
        if (glType == GL11.GL_FLOAT) {
            return false;
        }
        // OpenGL fixed-function glColorPointer / glNormalPointer normalize integer components;
        // glTexCoordPointer (UV1 overlay / UV2 lightmap short/ubyte) passes raw values to texture matrix.
        VertexFormatElement.Usage usage = element.getUsage();
        return usage == VertexFormatElement.Usage.COLOR
                || usage == VertexFormatElement.Usage.NORMAL
                || (usage == VertexFormatElement.Usage.GENERIC && element.getIndex() == ATTR_AT_TANGENT);
    }
}
