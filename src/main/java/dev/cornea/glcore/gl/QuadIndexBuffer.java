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

import org.lwjgl.opengl.GL15;
import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;

/**
 * Shared auto-growing {@code GL_ELEMENT_ARRAY_BUFFER} that converts {@code GL_QUADS}
 * vertex streams into indexed {@code GL_TRIANGLES} ({@code 0, 1, 2, 0, 2, 3} per quad).
 */
public final class QuadIndexBuffer {
    private static final int INITIAL_QUADS = 16384;
    private static final int INDICES_PER_QUAD = 6;

    private int eboId;
    private int capacityQuads;

    public void init() {
        if (eboId == 0) {
            eboId = GL15.glGenBuffers();
        }
    }

    public int getEboId() {
        return eboId;
    }

    /**
     * Ensures the bound {@code GL_ELEMENT_ARRAY_BUFFER} holds at least {@code quadCount} quads,
     * keeping this buffer bound to {@code GL_ELEMENT_ARRAY_BUFFER} on the active VAO.
     */
    public void bindAndEnsureQuads(int quadCount) {
        if (eboId == 0) {
            init();
        }
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, eboId);
        if (quadCount <= capacityQuads) {
            return;
        }
        int newCapacity = Math.max(INITIAL_QUADS, capacityQuads > 0 ? capacityQuads : INITIAL_QUADS);
        while (newCapacity < quadCount) {
            newCapacity *= 2;
        }
        uploadIndices(newCapacity);
        capacityQuads = newCapacity;
    }

    private static void uploadIndices(int quadCount) {
        int indexCount = quadCount * INDICES_PER_QUAD;
        IntBuffer indices = MemoryUtil.memAllocInt(indexCount);
        try {
            for (int q = 0; q < quadCount; q++) {
                int base = q * 4;
                indices.put(base);
                indices.put(base + 1);
                indices.put(base + 2);
                indices.put(base);
                indices.put(base + 2);
                indices.put(base + 3);
            }
            indices.flip();
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(indices);
        }
    }
}
