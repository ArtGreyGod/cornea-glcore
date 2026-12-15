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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Replaces fixed-function OpenGL 2.1 calls inside {@link GlStateManager} with software state tracking,
 * Core 4.1 compatible texture/parameter translation, and draw redirection to {@link dev.cornea.glcore.gl.CoreDrawEngine}.
 */
@Mixin(GlStateManager.class)
public abstract class GlStateManagerMixin {
    @Shadow
    private static int activeTexture;

    // -------------------------------------------------------------------------
    // Attrib Push / Pop
    // -------------------------------------------------------------------------

    @Inject(method = "_pushLightingAttributes()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_pushLightingAttributes(CallbackInfo ci) {
        cornea_pushAttrib(GlCoreState.GL_LIGHTING_BIT | GlCoreState.GL_ENABLE_BIT);
        ci.cancel();
    }

    @Inject(method = "_pushTextureAttributes()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_pushTextureAttributes(CallbackInfo ci) {
        cornea_pushAttrib(GlCoreState.GL_TEXTURE_BIT | GlCoreState.GL_ENABLE_BIT);
        ci.cancel();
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

    @Inject(method = "_popAttributes()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_popAttributes(CallbackInfo ci) {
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
        ci.cancel();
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

    @Inject(method = "_alphaFunc(IF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_alphaFunc(int func, float ref, CallbackInfo ci) {
        GlCoreState state = GlCoreContext.get().state();
        state.alphaTestFunc = func;
        state.alphaTestRef = ref;
        ci.cancel();
    }

    @Inject(method = "_colorMaterial(II)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_colorMaterial(int face, int mode, CallbackInfo ci) {
        GlCoreState state = GlCoreContext.get().state();
        state.colorMaterialFace = face;
        state.colorMaterialMode = mode;
        ci.cancel();
    }

    @Inject(method = "_light(IILjava/nio/FloatBuffer;)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_light(int light, int pname, FloatBuffer params, CallbackInfo ci) {
        GlCoreContext.get().state().setLight(light, pname, params);
        ci.cancel();
    }

    @Inject(method = "_lightModel(ILjava/nio/FloatBuffer;)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_lightModel(int pname, FloatBuffer params, CallbackInfo ci) {
        GlCoreContext.get().state().setLightModel(pname, params);
        ci.cancel();
    }

    @Inject(method = "_normal3f(FFF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_normal3f(float x, float y, float z, CallbackInfo ci) {
        float[] n = GlCoreContext.get().state().currentNormal;
        n[0] = x;
        n[1] = y;
        n[2] = z;
        ci.cancel();
    }

    @Inject(method = "_shadeModel(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_shadeModel(int mode, CallbackInfo ci) {
        GlCoreContext.get().state().shadeModel = mode;
        ci.cancel();
    }

    // -------------------------------------------------------------------------
    // Fog
    // -------------------------------------------------------------------------

    @Inject(method = "_fogMode(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_fogMode(int mode, CallbackInfo ci) {
        GlCoreContext.get().state().fogMode = mode;
        ci.cancel();
    }

    @Inject(method = "_fogDensity(F)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_fogDensity(float density, CallbackInfo ci) {
        GlCoreContext.get().state().fogDensity = density;
        ci.cancel();
    }

    @Inject(method = "_fogStart(F)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_fogStart(float start, CallbackInfo ci) {
        GlCoreContext.get().state().fogStart = start;
        ci.cancel();
    }

    @Inject(method = "_fogEnd(F)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_fogEnd(float end, CallbackInfo ci) {
        GlCoreContext.get().state().fogEnd = end;
        ci.cancel();
    }

    @Inject(method = "_fog(I[F)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_fog(int pname, float[] params, CallbackInfo ci) {
        if (pname == GlCoreState.GL_FOG_COLOR) {
            GlCoreContext.get().state().setFogColor(params);
        } else if (params != null && params.length > 0) {
            GlCoreContext.get().state().setFogParam(pname, params[0]);
        }
        ci.cancel();
    }

    @Inject(method = "_fogi(II)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_fogi(int pname, int param, CallbackInfo ci) {
        GlCoreContext.get().state().setFogInt(pname, param);
        ci.cancel();
    }

    // -------------------------------------------------------------------------
    // TexEnv & TexGen
    // -------------------------------------------------------------------------

    @Inject(method = "_texEnv(III)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texEnv(int target, int pname, int param, CallbackInfo ci) {
        GlCoreContext.get().state().setTexEnv(target, pname, param);
        ci.cancel();
    }

    @Inject(method = "_texGenMode(Lcom/mojang/blaze3d/platform/GlStateManager$TexGen;I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texGenMode(GlStateManager.TexGen coord, int mode, CallbackInfo ci) {
        GlCoreContext.get().state().texGenMode[cornea_texGenSlot(coord)] = mode;
        ci.cancel();
    }

    @Inject(method = "_texGenParam(Lcom/mojang/blaze3d/platform/GlStateManager$TexGen;ILjava/nio/FloatBuffer;)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texGenParam(GlStateManager.TexGen coord, int pname, FloatBuffer params, CallbackInfo ci) {
        int enumCoord = GlCoreState.GL_S + cornea_texGenSlot(coord);
        GlCoreContext.get().state().setTexGenParam(enumCoord, pname, params);
        ci.cancel();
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

    @Inject(method = "_activeTexture(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_activeTexture(int texture, CallbackInfo ci) {
        GlCoreState state = GlCoreContext.get().state();
        int unit = texture - GL13.GL_TEXTURE0;
        if (unit >= 0 && unit < GlCoreState.MAX_TEXTURE_UNITS && unit != state.activeTextureUnit) {
            state.activeTextureUnit = unit;
            activeTexture = unit;
            GL13.glActiveTexture(texture);
        }
        ci.cancel();
    }

    @Inject(method = "glActiveTexture(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_glActiveTexture(int texture, CallbackInfo ci) {
        GlCoreState state = GlCoreContext.get().state();
        int unit = texture - GL13.GL_TEXTURE0;
        if (unit >= 0 && unit < GlCoreState.MAX_TEXTURE_UNITS) {
            state.activeTextureUnit = unit;
            activeTexture = unit;
        }
        GL13.glActiveTexture(texture);
        ci.cancel();
    }

    @Inject(method = "_enableTexture()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_enableTexture(CallbackInfo ci) {
        GlCoreState state = GlCoreContext.get().state();
        state.textureEnabled[state.activeTextureUnit] = true;
        ci.cancel();
    }

    @Inject(method = "_disableTexture()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_disableTexture(CallbackInfo ci) {
        GlCoreState state = GlCoreContext.get().state();
        state.textureEnabled[state.activeTextureUnit] = false;
        ci.cancel();
    }

    @Inject(method = "_bindTexture(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_bindTexture(int texture, CallbackInfo ci) {
        GlCoreState state = GlCoreContext.get().state();
        int unit = state.activeTextureUnit;
        state.boundTextures2D[unit] = texture;
        if (texture != state.glCachedBoundTextures2D[unit]) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            state.glCachedBoundTextures2D[unit] = texture;
        }
        ci.cancel();
    }

    @Inject(method = "_deleteTexture(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_deleteTexture(int texture, CallbackInfo ci) {
        GL11.glDeleteTextures(texture);
        GlCoreState state = GlCoreContext.get().state();
        for (int u = 0; u < GlCoreState.MAX_TEXTURE_UNITS; u++) {
            if (state.boundTextures2D[u] == texture) {
                state.boundTextures2D[u] = 0;
            }
            if (state.glCachedBoundTextures2D[u] == texture) {
                state.glCachedBoundTextures2D[u] = -1;
            }
        }
        ci.cancel();
    }

    @Inject(method = "getActiveTextureName()I", at = @At("HEAD"), cancellable = true)
    private static void cornea_getActiveTextureName(CallbackInfoReturnable<Integer> cir) {
        GlCoreState state = GlCoreContext.get().state();
        cir.setReturnValue(state.boundTextures2D[state.activeTextureUnit]);
    }

    @Inject(method = "_texImage2D(IIIIIIIILjava/nio/IntBuffer;)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texImage2D(
            int target, int level, int internalFormat, int width, int height,
            int border, int format, int type, IntBuffer pixels, CallbackInfo ci) {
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
        ci.cancel();
    }

    @Inject(method = "_texSubImage2D(IIIIIIIIJ)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texSubImage2D(
            int target, int level, int xOffset, int yOffset, int width, int height,
            int format, int type, long pixels, CallbackInfo ci) {
        int coreFormat = TextureFormatRemapper.remapPixelFormat(format);
        GL11.glTexSubImage2D(target, level, xOffset, yOffset, width, height, coreFormat, type, pixels);
        GlCoreContext.get().checkError("_texSubImage2D");
        ci.cancel();
    }

    @Inject(method = "_getTexImage(IIIIJ)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_getTexImage(int target, int level, int format, int type, long pixels, CallbackInfo ci) {
        int coreFormat = TextureFormatRemapper.remapPixelFormat(format);
        GL11.glGetTexImage(target, level, coreFormat, type, pixels);
        ci.cancel();
    }

    @Inject(method = "_texParameter(III)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texParameterInt(int target, int pname, int param, CallbackInfo ci) {
        if (!TextureFormatRemapper.isUnsupportedCoreTexParam(pname)) {
            int remapped = TextureFormatRemapper.remapTexParamInt(pname, param);
            GL11.glTexParameteri(target, pname, remapped);
        }
        ci.cancel();
    }

    @Inject(method = "_texParameter(IIF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texParameterFloat(int target, int pname, float param, CallbackInfo ci) {
        if (!TextureFormatRemapper.isUnsupportedCoreTexParam(pname)) {
            float remapped = TextureFormatRemapper.remapTexParamFloat(pname, param);
            GL11.glTexParameterf(target, pname, remapped);
        }
        ci.cancel();
    }

    // -------------------------------------------------------------------------
    // Software Matrix Stack
    // -------------------------------------------------------------------------

    @Inject(method = "_matrixMode(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_matrixMode(int mode, CallbackInfo ci) {
        GlCoreContext.get().state().matrixMode = mode;
        ci.cancel();
    }

    @Inject(method = "_loadIdentity()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_loadIdentity(CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().loadIdentity();
        ci.cancel();
    }

    @Inject(method = "_pushMatrix()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_pushMatrix(CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().push();
        ci.cancel();
    }

    @Inject(method = "_popMatrix()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_popMatrix(CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().pop();
        ci.cancel();
    }

    @Inject(method = "_getMatrix(ILjava/nio/FloatBuffer;)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_getMatrix(int pname, FloatBuffer matrix, CallbackInfo ci) {
        GlCoreContext.get().state().matrixStackForQuery(pname).store(matrix);
        ci.cancel();
    }

    @Inject(method = "_ortho(DDDDDD)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_ortho(double left, double right, double bottom, double top, double nearVal, double farVal, CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().ortho(left, right, bottom, top, nearVal, farVal);
        ci.cancel();
    }

    @Inject(method = "_rotatef(FFFF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_rotatef(float angle, float x, float y, float z, CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().rotate(angle, x, y, z);
        ci.cancel();
    }

    @Inject(method = "_scalef(FFF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_scalef(float x, float y, float z, CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().scale(x, y, z);
        ci.cancel();
    }

    @Inject(method = "_scaled(DDD)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_scaled(double x, double y, double z, CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().scale(x, y, z);
        ci.cancel();
    }

    @Inject(method = "_translatef(FFF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_translatef(float x, float y, float z, CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().translate(x, y, z);
        ci.cancel();
    }

    @Inject(method = "_translated(DDD)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_translated(double x, double y, double z, CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().translate(x, y, z);
        ci.cancel();
    }

    @Inject(method = "_multMatrix(Ljava/nio/FloatBuffer;)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_multMatrixBuffer(FloatBuffer matrix, CallbackInfo ci) {
        GlCoreContext.get().state().activeMatrixStack().multMatrix(matrix);
        ci.cancel();
    }

    // Also override Matrix4f overload directly to avoid temporary static FloatBuffer interactions if needed,
    // or allow vanilla _multMatrix(Matrix4f) which delegates to _multMatrix(MATRIX_BUFFER). Intercepting FloatBuffer catches both.

    // -------------------------------------------------------------------------
    // Fixed-Function Vertex Attributes, Client State & Draw
    // -------------------------------------------------------------------------

    @Inject(method = "_color4f(FFFF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_color4f(float r, float g, float b, float a, CallbackInfo ci) {
        float[] color = GlCoreContext.get().state().currentColor;
        color[0] = r;
        color[1] = g;
        color[2] = b;
        color[3] = a;
        ci.cancel();
    }

    @Inject(method = "_clearCurrentColor()V", at = @At("HEAD"), cancellable = true)
    private static void cornea_clearCurrentColor(CallbackInfo ci) {
        // Only invalidate vanilla's dirty sentinel; preserve GlCoreState.currentColor for subsequent draws.
        ci.cancel();
    }

    @Inject(method = "_glClientActiveTexture(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_glClientActiveTexture(int texture, CallbackInfo ci) {
        GlCoreContext.get().state().setClientActiveTextureUnit(texture);
        ci.cancel();
    }

    @Inject(method = "_glMultiTexCoord2f(IFF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_glMultiTexCoord2f(int target, float s, float t, CallbackInfo ci) {
        int unit = target - GL13.GL_TEXTURE0;
        if (unit >= 0 && unit < GlCoreState.MAX_TEXTURE_UNITS) {
            float[] tc = GlCoreContext.get().state().currentTexCoords[unit];
            tc[0] = s;
            tc[1] = t;
            tc[2] = 0.0f;
            tc[3] = 1.0f;
        }
        ci.cancel();
    }

    @Inject(method = "_enableClientState(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_enableClientState(int cap, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "_disableClientState(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_disableClientState(int cap, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "_vertexPointer(IIIJ)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_vertexPointer(int size, int type, int stride, long pointer, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "_colorPointer(IIIJ)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_colorPointer(int size, int type, int stride, long pointer, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "_texCoordPointer(IIIJ)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_texCoordPointer(int size, int type, int stride, long pointer, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "_normalPointer(IIJ)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_normalPointer(int type, int stride, long pointer, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "_disableVertexAttribArray(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_disableVertexAttribArray(int index, CallbackInfo ci) {
        // Vanilla 1.16.1 bug: calls glEnableVertexAttribArray instead of glDisableVertexAttribArray.
        GL20.glDisableVertexAttribArray(index);
        ci.cancel();
    }

    @Inject(method = "_drawArrays(III)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_drawArrays(int mode, int first, int count, CallbackInfo ci) {
        GlCoreContext.get().drawEngine().drawBoundArrays(mode, first, count);
        ci.cancel();
    }

    // -------------------------------------------------------------------------
    // Core 4.1 Compliance Guards & Queries
    // -------------------------------------------------------------------------

    @Inject(method = "_glUseProgram(I)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_glUseProgram(int program, CallbackInfo ci) {
        GlCoreContext.get().state().externalProgram = program;
        GL20.glUseProgram(program);
        ci.cancel();
    }

    @Inject(method = "_lineWidth(F)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_lineWidth(float width, CallbackInfo ci) {
        GL11.glLineWidth(GlCoreContext.get().clampLineWidth(width));
        ci.cancel();
    }

    @Inject(method = "_pixelTransfer(IF)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_pixelTransfer(int param, float value, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "_polygonMode(II)V", at = @At("HEAD"), cancellable = true)
    private static void cornea_polygonMode(int face, int mode, CallbackInfo ci) {
        // Core 4.1 only accepts GL_FRONT_AND_BACK.
        GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, mode);
        ci.cancel();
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
