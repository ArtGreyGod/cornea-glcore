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

import it.unimi.dsi.fastutil.ints.IntList;

/**
 * Exposes {@link com.mojang.blaze3d.vertex.VertexFormat}'s byte offset list without allocating.
 */
public interface VertexFormatOffsetsAccess {
    IntList cornea_getOffsets();
}
