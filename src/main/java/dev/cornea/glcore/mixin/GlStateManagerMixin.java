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
import com.mojang.math.Matrix4f;
import dev.cornea.glcore.gl.GlCoreContext;
import dev.cornea.glcore.gl.TextureFormatRemapper;
import dev.cornea.glcore.state.GlCoreState;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Replaces fixed-function OpenGL 2.1 calls inside {@link GlStateManager} with software state tracking,
 * Core 4.1 compatible texture/parameter translation, and draw redirection to {@link dev.cornea.glcore.gl.CoreDrawEngine}.
 *
 * <p>Uses {@code @Overwrite} at a priority below the default so that injectors from other mods (notably Cornea's
 * own {@code HEAD}/{@code RETURN}/{@code FIELD} state hooks) apply to these bodies. Overwritten bodies must keep
 * writing the vanilla mirrors ({@code FOG}, {@code ALPHA_TEST}, {@code TEXTURES}) because those hooks read them.
 */
@Mixin(value = GlStateManager.class, priority = 500)
public abstract class GlStateManagerMixin {
    @Shadow
    private static int activeTexture;

    @Shadow
    @Final
    private static GlStateManager.AlphaState ALPHA_TEST;

    @Shadow
    @Final
    private static GlStateManager.FogState FOG;

    @Shadow
    @Final
    private static GlStateManager.TextureState[] TEXTURES;

    // -------------------------------------------------------------------------
    // Attrib Push / Pop
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _pushLightingAttributes() {
        cornea_pushAttrib(GlCoreState.GL_LIGHTING_BIT | GlCoreState.GL_ENABLE_BIT);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _pushTextureAttributes() {
        cornea_pushAttrib(GlCoreState.GL_TEXTURE_BIT | GlCoreState.GL_ENABLE_BIT);
    }

    @Unique
    private static void cornea_pushAttrib(int mask) {
        GlCoreState.AttribSnapshot snap = new GlCoreState.AttribSnapshot();
        if ((mask & GlCoreState.GL_ENABLE_BIT) != 0) {
            snap.coreBlendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
            snap.coreDepthTestEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            snap.coreCullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            snap.coreColorLogicOpEnabled = GL11.glIsEnabled(GL11.GL_COLOR_LOGIC_OP);
            snap.corePolygonOffsetFillEnabled = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
            snap.corePolygonOffsetLineEnabled = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_LINE);
            snap.coreStencilTestEnabled = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
            snap.coreScissorTestEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        }
        GlCoreContext.get().state().pushAttributes(mask, snap);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _popAttributes() {
        GlCoreState state = GlCoreContext.get().state();
        GlCoreState.AttribSnapshot snap = state.popAttributes();
        if (snap != null) {
            if ((snap.mask & GlCoreState.GL_ENABLE_BIT) != 0) {
                cornea_setCap(GL11.GL_BLEND, snap.coreBlendEnabled);
                cornea_setCap(GL11.GL_DEPTH_TEST, snap.coreDepthTestEnabled);
                cornea_setCap(GL11.GL_CULL_FACE, snap.coreCullEnabled);
                cornea_setCap(GL11.GL_COLOR_LOGIC_OP, snap.coreColorLogicOpEnabled);
                cornea_setCap(GL11.GL_POLYGON_OFFSET_FILL, snap.corePolygonOffsetFillEnabled);
                cornea_setCap(GL11.GL_POLYGON_OFFSET_LINE, snap.corePolygonOffsetLineEnabled);
                cornea_setCap(GL11.GL_STENCIL_TEST, snap.coreStencilTestEnabled);
                cornea_setCap(GL11.GL_SCISSOR_TEST, snap.coreScissorTestEnabled);
                GlCoreContext.get().bumpAttribPopGeneration();
            }
            if ((snap.mask & (GlCoreState.GL_TEXTURE_BIT | GlCoreState.GL_ENABLE_BIT)) != 0) {
                for (int u = 0; u < GlCoreState.MAX_TEXTURE_UNITS; u++) {
                    int expected = state.boundTextures2D[u];
                    cornea_mirrorBinding(u, expected);
                    if (expected != state.glCachedBoundTextures2D[u]) {
                        GL13.glActiveTexture(GL13.GL_TEXTURE0 + u);
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, expected);
                        state.glCachedBoundTextures2D[u] = expected;
                    }
                }
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + state.activeTextureUnit);
                activeTexture = state.activeTextureUnit;
            }
        }
    }

    @Unique
    private static void cornea_mirrorBinding(int unit, int texture) {
        // Vanilla only allocates 12 units; Cornea raises that to the hardware limit.
        if (unit < TEXTURES.length) {
            TEXTURES[unit].binding = texture;
        }
    }

    @Unique
    private static void cornea_setCap(int cap, boolean enabled) {
        if (enabled) {
            GL11.glEnable(cap);
        } else {
            GL11.glDisable(cap);
        }
    }

    // -------------------------------------------------------------------------
    // Alpha Test, Lighting & Shading
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _alphaFunc(int func, float ref) {
        GlCoreState state = GlCoreContext.get().state();
        state.alphaTestFunc = func;
        state.alphaTestRef = ref;
        ALPHA_TEST.func = func;
        ALPHA_TEST.reference = ref;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _colorMaterial(int face, int mode) {
        GlCoreState state = GlCoreContext.get().state();
        state.colorMaterialFace = face;
        state.colorMaterialMode = mode;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _light(int light, int pname, FloatBuffer params) {
        GlCoreContext.get().state().setLight(light, pname, params);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _lightModel(int pname, FloatBuffer params) {
        GlCoreContext.get().state().setLightModel(pname, params);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _normal3f(float x, float y, float z) {
        float[] n = GlCoreContext.get().state().currentNormal;
        n[0] = x;
        n[1] = y;
        n[2] = z;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _shadeModel(int mode) {
        GlCoreContext.get().state().shadeModel = mode;
    }

    // -------------------------------------------------------------------------
    // Fog
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _fogMode(int mode) {
        GlCoreContext.get().state().fogMode = mode;
        FOG.mode = mode;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _fogDensity(float density) {
        GlCoreContext.get().state().fogDensity = density;
        FOG.density = density;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _fogStart(float start) {
        GlCoreContext.get().state().fogStart = start;
        FOG.start = start;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _fogEnd(float end) {
        GlCoreContext.get().state().fogEnd = end;
        FOG.end = end;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _fog(int pname, float[] params) {
        if (pname == GlCoreState.GL_FOG_COLOR) {
            GlCoreContext.get().state().setFogColor(params);
        } else if (params != null && params.length > 0) {
            GlCoreContext.get().state().setFogParam(pname, params[0]);
        }
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _fogi(int pname, int param) {
        GlCoreContext.get().state().setFogInt(pname, param);
    }

    // -------------------------------------------------------------------------
    // TexEnv & TexGen
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texEnv(int target, int pname, int param) {
        GlCoreContext.get().state().setTexEnv(target, pname, param);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texGenMode(GlStateManager.TexGen coord, int mode) {
        GlCoreContext.get().state().texGenMode[cornea_texGenSlot(coord)] = mode;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texGenParam(GlStateManager.TexGen coord, int pname, FloatBuffer params) {
        int enumCoord = GlCoreState.GL_S + cornea_texGenSlot(coord);
        GlCoreContext.get().state().setTexGenParam(enumCoord, pname, params);
    }

    @Unique
    private static int cornea_texGenSlot(GlStateManager.TexGen coord) {
        switch (coord) {
            case T: return 1;
            case R: return 2;
            case Q: return 3;
            case S:
            default:
                return 0;
        }
    }

    // -------------------------------------------------------------------------
    // Textures & Legacy Texture Format Translation
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _activeTexture(int texture) {
        GlCoreState state = GlCoreContext.get().state();
        int unit = texture - GL13.GL_TEXTURE0;
        if (unit >= 0 && unit < GlCoreState.MAX_TEXTURE_UNITS && unit != state.activeTextureUnit) {
            state.activeTextureUnit = unit;
            activeTexture = unit;
            GL13.glActiveTexture(texture);
        }
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void glActiveTexture(int texture) {
        GlCoreState state = GlCoreContext.get().state();
        int unit = texture - GL13.GL_TEXTURE0;
        if (unit >= 0 && unit < GlCoreState.MAX_TEXTURE_UNITS) {
            state.activeTextureUnit = unit;
            activeTexture = unit;
        }
        GL13.glActiveTexture(texture);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _enableTexture() {
        GlCoreState state = GlCoreContext.get().state();
        state.textureEnabled[state.activeTextureUnit] = true;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _disableTexture() {
        GlCoreState state = GlCoreContext.get().state();
        state.textureEnabled[state.activeTextureUnit] = false;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _bindTexture(int texture) {
        GlCoreState state = GlCoreContext.get().state();
        int unit = state.activeTextureUnit;
        state.boundTextures2D[unit] = texture;
        cornea_mirrorBinding(unit, texture);
        if (texture != state.glCachedBoundTextures2D[unit]) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            state.glCachedBoundTextures2D[unit] = texture;
        }
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _deleteTexture(int texture) {
        GL11.glDeleteTextures(texture);
        GlCoreState state = GlCoreContext.get().state();
        for (int u = 0; u < GlCoreState.MAX_TEXTURE_UNITS; u++) {
            if (state.boundTextures2D[u] == texture) {
                state.boundTextures2D[u] = 0;
                cornea_mirrorBinding(u, 0);
            }
            if (state.glCachedBoundTextures2D[u] == texture) {
                state.glCachedBoundTextures2D[u] = -1;
            }
        }
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static int getActiveTextureName() {
        GlCoreState state = GlCoreContext.get().state();
        return state.boundTextures2D[state.activeTextureUnit];
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texImage2D(
            int target, int level, int internalFormat, int width, int height,
            int border, int format, int type, IntBuffer pixels) {
        TextureFormatRemapper.RemappedImageFormat remapped = TextureFormatRemapper.remapTexImage2D(internalFormat, format);
        GL11.glTexImage2D(target, level, remapped.internalFormat, width, height, border, remapped.format, type, pixels);
        TextureFormatRemapper.applySwizzleIfNeeded(target, remapped.swizzleRgba);
        if (target == GL11.GL_PROXY_TEXTURE_2D) {
            // RenderSystem.maxSupportedTextureSize() intentionally probes oversized proxy dimensions.
            while (GL11.glGetError() != GL11.GL_NO_ERROR) {
                // Drain expected GL_INVALID_VALUE from proxy size probe
            }
        } else {
            GlCoreContext.get().checkError("_texImage2D");
        }
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texSubImage2D(
            int target, int level, int xOffset, int yOffset, int width, int height,
            int format, int type, long pixels) {
        int coreFormat = TextureFormatRemapper.remapPixelFormat(format);
        GL11.glTexSubImage2D(target, level, xOffset, yOffset, width, height, coreFormat, type, pixels);
        GlCoreContext.get().checkError("_texSubImage2D");
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _getTexImage(int target, int level, int format, int type, long pixels) {
        int coreFormat = TextureFormatRemapper.remapPixelFormat(format);
        GL11.glGetTexImage(target, level, coreFormat, type, pixels);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texParameter(int target, int pname, int param) {
        if (!TextureFormatRemapper.isUnsupportedCoreTexParam(pname)) {
            int remapped = TextureFormatRemapper.remapTexParamInt(pname, param);
            GL11.glTexParameteri(target, pname, remapped);
        }
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texParameter(int target, int pname, float param) {
        if (!TextureFormatRemapper.isUnsupportedCoreTexParam(pname)) {
            float remapped = TextureFormatRemapper.remapTexParamFloat(pname, param);
            GL11.glTexParameterf(target, pname, remapped);
        }
    }

    // -------------------------------------------------------------------------
    // Software Matrix Stack
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _matrixMode(int mode) {
        GlCoreContext.get().state().matrixMode = mode;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _loadIdentity() {
        GlCoreContext.get().state().activeMatrixStack().loadIdentity();
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _pushMatrix() {
        GlCoreContext.get().state().activeMatrixStack().push();
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _popMatrix() {
        GlCoreContext.get().state().activeMatrixStack().pop();
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _getMatrix(int pname, FloatBuffer matrix) {
        GlCoreContext.get().state().matrixStackForQuery(pname).store(matrix);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _ortho(double left, double right, double bottom, double top, double nearVal, double farVal) {
        GlCoreContext.get().state().activeMatrixStack().ortho(left, right, bottom, top, nearVal, farVal);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _rotatef(float angle, float x, float y, float z) {
        GlCoreContext.get().state().activeMatrixStack().rotate(angle, x, y, z);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _scalef(float x, float y, float z) {
        GlCoreContext.get().state().activeMatrixStack().scale(x, y, z);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _scaled(double x, double y, double z) {
        GlCoreContext.get().state().activeMatrixStack().scale(x, y, z);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _translatef(float x, float y, float z) {
        GlCoreContext.get().state().activeMatrixStack().translate(x, y, z);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _translated(double x, double y, double z) {
        GlCoreContext.get().state().activeMatrixStack().translate(x, y, z);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _multMatrix(FloatBuffer matrix) {
        GlCoreContext.get().state().activeMatrixStack().multMatrix(matrix);
    }

    // Also override Matrix4f overload directly to avoid temporary static FloatBuffer interactions if needed,
    // or allow vanilla _multMatrix(Matrix4f) which delegates to _multMatrix(MATRIX_BUFFER). Intercepting FloatBuffer catches both.

    // -------------------------------------------------------------------------
    // Fixed-Function Vertex Attributes, Client State & Draw
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _color4f(float r, float g, float b, float a) {
        float[] color = GlCoreContext.get().state().currentColor;
        color[0] = r;
        color[1] = g;
        color[2] = b;
        color[3] = a;
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _clearCurrentColor() {
        // Only invalidate vanilla's dirty sentinel; preserve GlCoreState.currentColor for subsequent draws.
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _glClientActiveTexture(int texture) {
        GlCoreContext.get().state().setClientActiveTextureUnit(texture);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _glMultiTexCoord2f(int target, float s, float t) {
        int unit = target - GL13.GL_TEXTURE0;
        if (unit >= 0 && unit < GlCoreState.MAX_TEXTURE_UNITS) {
            float[] tc = GlCoreContext.get().state().currentTexCoords[unit];
            tc[0] = s;
            tc[1] = t;
            tc[2] = 0.0f;
            tc[3] = 1.0f;
        }
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _enableClientState(int cap) {
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _disableClientState(int cap) {
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _vertexPointer(int size, int type, int stride, long pointer) {
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _colorPointer(int size, int type, int stride, long pointer) {
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _texCoordPointer(int size, int type, int stride, long pointer) {
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _normalPointer(int type, int stride, long pointer) {
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _disableVertexAttribArray(int index) {
        // Vanilla 1.16.1 bug: calls glEnableVertexAttribArray instead of glDisableVertexAttribArray.
        GL20.glDisableVertexAttribArray(index);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _drawArrays(int mode, int first, int count) {
        GlCoreContext.get().drawEngine().drawBoundArrays(mode, first, count);
    }

    // -------------------------------------------------------------------------
    // Core 4.1 Compliance Guards & Queries
    // -------------------------------------------------------------------------

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _glUseProgram(int program) {
        GlCoreContext.get().state().externalProgram = program;
        GL20.glUseProgram(program);
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _lineWidth(float width) {
        GL11.glLineWidth(GlCoreContext.get().clampLineWidth(width));
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _pixelTransfer(int param, float value) {
    }

    /**
     * @author Cornea contributors
     * @reason Not available in an OpenGL 4.1 core context; emulated by cornea-glcore.
     */
    @Overwrite
    public static void _polygonMode(int face, int mode) {
        // Core 4.1 only accepts GL_FRONT_AND_BACK.
        GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, mode);
    }

    @Inject(method = "_getString(I)Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private static void cornea_getString(int name, CallbackInfoReturnable<String> cir) {
        if (name == GL11.GL_EXTENSIONS) {
            int count = GL11.glGetInteger(GL30.GL_NUM_EXTENSIONS);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < count; i++) {
                if (i > 0) {
                    sb.append(' ');
                }
                sb.append(GL30.glGetStringi(GL11.GL_EXTENSIONS, i));
            }
            cir.setReturnValue(sb.toString());
        }
    }

    @Inject(method = "_getInteger(I)I", at = @At("HEAD"), cancellable = true)
    private static void cornea_getInteger(int pname, CallbackInfoReturnable<Integer> cir) {
        GlCoreState state = GlCoreContext.get().state();
        if (pname == GlCoreState.GL_MATRIX_MODE) {
            cir.setReturnValue(state.matrixMode);
        } else if (pname == GlCoreState.GL_ALPHA_TEST_FUNC) {
            cir.setReturnValue(state.alphaTestFunc);
        } else if (pname == GlCoreState.GL_MAX_LIGHTS) {
            cir.setReturnValue(GlCoreState.MAX_LIGHTS);
        }
    }
}
