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

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/**
 * Translates legacy fixed-function texture internal formats, pixel upload formats,
 * and texture parameters into OpenGL 4.1 Core equivalents with channel swizzles.
 */
public final class TextureFormatRemapper {
    public static final int GL_INTENSITY = 0x8049;
    public static final int GL_INTENSITY8 = 0x804B;
    public static final int GL_LUMINANCE = 0x1909;
    public static final int GL_LUMINANCE8 = 0x8040;
    public static final int GL_LUMINANCE_ALPHA = 0x190A;
    public static final int GL_LUMINANCE8_ALPHA8 = 0x8045;
    public static final int GL_ALPHA8 = 0x803C;
    public static final int GL_CLAMP = 0x2900;

    private TextureFormatRemapper() {
    }

    public static final class RemappedImageFormat {
        public final int internalFormat;
        public final int format;
        public final int[] swizzleRgba;

        RemappedImageFormat(int internalFormat, int format, int[] swizzleRgba) {
            this.internalFormat = internalFormat;
            this.format = format;
            this.swizzleRgba = swizzleRgba;
        }
    }

    public static RemappedImageFormat remapTexImage2D(int internalFormat, int format) {
        switch (internalFormat) {
            case GL_INTENSITY:
            case GL_INTENSITY8:
                // FontTexture allocates with GL_INTENSITY internalFormat and GL_RGBA null data.
                return new RemappedImageFormat(
                        GL30.GL_R8,
                        GL11.GL_RED,
                        new int[] { GL11.GL_RED, GL11.GL_RED, GL11.GL_RED, GL11.GL_RED });
            case GL_LUMINANCE:
            case GL_LUMINANCE8:
                return new RemappedImageFormat(
                        GL30.GL_R8,
                        GL11.GL_RED,
                        new int[] { GL11.GL_RED, GL11.GL_RED, GL11.GL_RED, GL11.GL_ONE });
            case GL_LUMINANCE_ALPHA:
            case GL_LUMINANCE8_ALPHA8:
                return new RemappedImageFormat(
                        GL30.GL_RG8,
                        GL30.GL_RG,
                        new int[] { GL11.GL_RED, GL11.GL_RED, GL11.GL_RED, GL11.GL_GREEN });
            case GL11.GL_ALPHA:
            case GL_ALPHA8:
                return new RemappedImageFormat(
                        GL30.GL_R8,
                        GL11.GL_RED,
                        new int[] { GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_RED });
            default:
                return new RemappedImageFormat(internalFormat, remapPixelFormat(format), null);
        }
    }

    public static int remapPixelFormat(int format) {
        switch (format) {
            case GL_INTENSITY:
            case GL_LUMINANCE:
            case GL11.GL_ALPHA:
                return GL11.GL_RED;
            case GL_LUMINANCE_ALPHA:
                return GL30.GL_RG;
            default:
                return format;
        }
    }

    public static void applySwizzleIfNeeded(int target, int[] swizzleRgba) {
        if (swizzleRgba != null && (target == GL11.GL_TEXTURE_2D || target == GL12.GL_TEXTURE_3D)) {
            GL11.glTexParameteriv(target, GL33.GL_TEXTURE_SWIZZLE_RGBA, swizzleRgba);
        }
    }

    public static boolean isUnsupportedCoreTexParam(int pname) {
        return pname == GL14.GL_GENERATE_MIPMAP;
    }

    public static int remapTexParamInt(int pname, int param) {
        if ((pname == GL11.GL_TEXTURE_WRAP_S || pname == GL11.GL_TEXTURE_WRAP_T || pname == GL12.GL_TEXTURE_WRAP_R)
                && param == GL_CLAMP) {
            return GL12.GL_CLAMP_TO_EDGE;
        }
        return param;
    }

    public static float remapTexParamFloat(int pname, float param) {
        if ((pname == GL11.GL_TEXTURE_WRAP_S || pname == GL11.GL_TEXTURE_WRAP_T || pname == GL12.GL_TEXTURE_WRAP_R)
                && param == (float) GL_CLAMP) {
            return (float) GL12.GL_CLAMP_TO_EDGE;
        }
        return param;
    }
}
