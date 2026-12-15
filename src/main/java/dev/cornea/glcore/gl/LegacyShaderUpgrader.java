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

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Upgrades vanilla Minecraft 1.16.1 {@code #version 110} GLSL shaders to {@code #version 410 core}.
 */
public final class LegacyShaderUpgrader {
    public static final int GL_FRAGMENT_SHADER = 0x8B30;
    public static final int GL_VERTEX_SHADER = 0x8B31;

    private static final Pattern VERSION_LINE = Pattern.compile("(?m)^\\s*#version\\s+\\d+(?:\\s+\\w+)?\\s*$");
    private static final Pattern IDENTIFIER = Pattern.compile("\\b([A-Za-z_][A-Za-z0-9_]*)\\b");
    private static final Map<String, String> FRAG_TEXTURE_RENAMES = new HashMap<>();

    static {
        FRAG_TEXTURE_RENAMES.put("texture2D", "texture");
        FRAG_TEXTURE_RENAMES.put("texture2DLod", "textureLod");
        FRAG_TEXTURE_RENAMES.put("texture2DProj", "textureProj");
        FRAG_TEXTURE_RENAMES.put("texture3D", "texture");
        FRAG_TEXTURE_RENAMES.put("textureCube", "texture");
        FRAG_TEXTURE_RENAMES.put("shadow2D", "texture");
    }

    private LegacyShaderUpgrader() {
    }

    public static String upgrade(String source, int shaderType) {
        if (source == null || source.isEmpty()) {
            return source;
        }
        if (isAlreadyCore410Plus(source)) {
            return source;
        }
        boolean isVertex = shaderType == GL_VERTEX_SHADER;
        StringBuilder out = new StringBuilder(source.length() + 128);
        boolean usesFragColor = !isVertex && source.contains("gl_FragColor");

        String withoutVersion = replaceVersionHeader(source);
        StringBuilder body = new StringBuilder(withoutVersion.length());
        rewriteCodeTokens(withoutVersion, isVertex, usesFragColor, body);

        out.append("#version 410 core\n");
        if (usesFragColor) {
            out.append("out vec4 corFragColor;\n");
        }
        out.append(body);
        return out.toString();
    }

    private static boolean isAlreadyCore410Plus(String source) {
        Matcher m = VERSION_LINE.matcher(source);
        if (!m.find()) {
            return false;
        }
        String line = m.group().trim();
        return line.contains("410") || line.contains("420") || line.contains("430")
                || line.contains("440") || line.contains("450") || line.contains("460");
    }

    private static String replaceVersionHeader(String source) {
        Matcher m = VERSION_LINE.matcher(source);
        if (m.find()) {
            String stripped = source.substring(0, m.start()) + source.substring(m.end());
            if (stripped.startsWith("\r\n")) {
                return stripped.substring(2);
            }
            if (stripped.startsWith("\n")) {
                return stripped.substring(1);
            }
            return stripped;
        }
        return source;
    }

    private static void rewriteCodeTokens(String input, boolean isVertex, boolean usesFragColor, StringBuilder out) {
        int len = input.length();
        int i = 0;
        while (i < len) {
            char c = input.charAt(i);
            // Preserve single-line comments verbatim
            if (c == '/' && i + 1 < len && input.charAt(i + 1) == '/') {
                int end = input.indexOf('\n', i + 2);
                if (end < 0) {
                    out.append(input, i, len);
                    break;
                }
                out.append(input, i, end + 1);
                i = end + 1;
                continue;
            }
            // Preserve block comments verbatim
            if (c == '/' && i + 1 < len && input.charAt(i + 1) == '*') {
                int end = input.indexOf("*/", i + 2);
                if (end < 0) {
                    out.append(input, i, len);
                    break;
                }
                out.append(input, i, end + 2);
                i = end + 2;
                continue;
            }
            // Process identifier token
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                i++;
                while (i < len) {
                    char ch = input.charAt(i);
                    if (Character.isLetterOrDigit(ch) || ch == '_') {
                        i++;
                    } else {
                        break;
                    }
                }
                String ident = input.substring(start, i);
                out.append(mapIdentifier(ident, isVertex, usesFragColor));
                continue;
            }
            out.append(c);
            i++;
        }
    }

    private static String mapIdentifier(String ident, boolean isVertex, boolean usesFragColor) {
        if (isVertex) {
            if ("attribute".equals(ident)) {
                return "in";
            }
            if ("varying".equals(ident)) {
                return "out";
            }
            String tex = FRAG_TEXTURE_RENAMES.get(ident);
            return tex != null ? tex : ident;
        }
        if ("varying".equals(ident)) {
            return "in";
        }
        if (usesFragColor && "gl_FragColor".equals(ident)) {
            return "corFragColor";
        }
        String tex = FRAG_TEXTURE_RENAMES.get(ident);
        return tex != null ? tex : ident;
    }
}
