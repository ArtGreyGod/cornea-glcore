/*
 * Cornea — OpenGL 4.1 Core emulation for Minecraft 1.16.1 Fabric
 * Copyright (C) 2026 Cornea contributors
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 */
package dev.cornea.glcore;

import dev.cornea.glcore.gl.LegacyShaderUpgrader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyShaderUpgraderTest {
    @Test
    void upgradesVertexShader110ToCore410() {
        String src = "#version 110\n"
                + "attribute vec4 Position;\n"
                + "varying vec2 texCoord;\n"
                + "void main() {\n"
                + "    texCoord = Position.xy;\n"
                + "    gl_Position = Position;\n"
                + "}\n";

        String upgraded = LegacyShaderUpgrader.upgrade(src, LegacyShaderUpgrader.GL_VERTEX_SHADER);
        assertTrue(upgraded.startsWith("#version 410 core\n"));
        assertTrue(upgraded.contains("in vec4 Position;"));
        assertTrue(upgraded.contains("out vec2 texCoord;"));
        assertFalse(upgraded.contains("attribute"));
        assertFalse(upgraded.contains("varying"));
    }

    @Test
    void upgradesFragmentShader110WithTextureAndFragColor() {
        String src = "#version 110\n"
                + "uniform sampler2D DiffuseSampler;\n"
                + "varying vec2 texCoord;\n"
                + "// varying texture2D gl_FragColor inside comment\n"
                + "void main() {\n"
                + "    gl_FragColor = texture2D(DiffuseSampler, texCoord);\n"
                + "}\n";

        String upgraded = LegacyShaderUpgrader.upgrade(src, LegacyShaderUpgrader.GL_FRAGMENT_SHADER);
        assertTrue(upgraded.startsWith("#version 410 core\nout vec4 corFragColor;\n"));
        assertTrue(upgraded.contains("in vec2 texCoord;"));
        assertTrue(upgraded.contains("corFragColor = texture(DiffuseSampler, texCoord);"));
        assertTrue(upgraded.contains("// varying texture2D gl_FragColor inside comment"));
        assertFalse(upgraded.contains("texture2D(DiffuseSampler"));
    }

    @Test
    void doesNotCorruptTextureWordOrAlreadyUpgradedShaders() {
        String alreadyCore = "#version 410 core\nin vec4 Position;\nout vec4 fragColor;\nvoid main() {}\n";
        assertEquals(alreadyCore, LegacyShaderUpgrader.upgrade(alreadyCore, LegacyShaderUpgrader.GL_VERTEX_SHADER));

        String partialMatchSrc = "#version 110\nvarying vec2 my_varying;\nvoid main() {\n    float attributesCount = 1.0;\n}\n";
        String upgraded = LegacyShaderUpgrader.upgrade(partialMatchSrc, LegacyShaderUpgrader.GL_VERTEX_SHADER);
        assertTrue(upgraded.contains("out vec2 my_varying;"));
        assertTrue(upgraded.contains("float attributesCount = 1.0;"));
    }
}
