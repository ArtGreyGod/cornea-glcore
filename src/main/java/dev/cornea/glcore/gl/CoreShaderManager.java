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

import dev.cornea.glcore.state.GlCoreState;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Compiles and manages OpenGL 4.1 Core fixed-function emulation shaders ({@code GL_SMOOTH} and {@code GL_FLAT}).
 */
public final class CoreShaderManager {
    public static final int ATTR_POSITION = 0;
    public static final int ATTR_COLOR = 1;
    public static final int ATTR_UV0 = 2;
    public static final int ATTR_UV1 = 3;
    public static final int ATTR_UV2 = 4;
    public static final int ATTR_NORMAL = 5;

    private static final String VERT_SOURCE =
            "#version 410 core\n"
            + "#define SHADE_QUALIFIER %s\n"
            + "in vec4 inPosition;\n"
            + "in vec4 inColor;\n"
            + "in vec4 inUV0;\n"
            + "in vec2 inUV1;\n"
            + "in vec2 inUV2;\n"
            + "in vec3 inNormal;\n"
            + "\n"
            + "uniform mat4 uProjection;\n"
            + "uniform mat4 uModelView;\n"
            + "uniform mat3 uNormalMatrix;\n"
            + "uniform mat4 uTexMatrix0;\n"
            + "uniform mat4 uTexMatrix1;\n"
            + "uniform mat4 uTexMatrix2;\n"
            + "\n"
            + "uniform int uLightingEnabled;\n"
            + "uniform int uColorMaterialEnabled;\n"
            + "uniform int uRescaleNormal;\n"
            + "uniform int uLightEnabledMask;\n"
            + "uniform vec4 uLightPos[8];\n"
            + "uniform vec4 uLightDiffuse[8];\n"
            + "uniform vec4 uLightAmbient[8];\n"
            + "uniform vec4 uLightModelAmbient;\n"
            + "\n"
            + "uniform int uTexGenEnabledMask;\n"
            + "uniform ivec4 uTexGenMode;\n"
            + "uniform vec4 uTexGenPlaneS;\n"
            + "uniform vec4 uTexGenPlaneT;\n"
            + "uniform vec4 uTexGenPlaneR;\n"
            + "uniform vec4 uTexGenPlaneQ;\n"
            + "\n"
            + "SHADE_QUALIFIER out vec4 vColor;\n"
            + "out vec4 vTex0;\n"
            + "out vec2 vTex1;\n"
            + "out vec2 vTex2;\n"
            + "out vec3 vEyePos;\n"
            + "\n"
            + "float computeTexGenCoord(int idx, int mode, vec4 plane, vec4 eyePos, vec4 objPos, float fallbackVal) {\n"
            + "    if ((uTexGenEnabledMask & (1 << idx)) == 0) {\n"
            + "        return fallbackVal;\n"
            + "    }\n"
            + "    if (mode == 9217) {\n" // GL_OBJECT_LINEAR
            + "        return dot(objPos, plane);\n"
            + "    }\n"
            + "    return dot(eyePos, plane);\n" // GL_EYE_LINEAR (default 9216)
            + "}\n"
            + "\n"
            + "void main() {\n"
            + "    vec4 eyePos = uModelView * inPosition;\n"
            + "    vEyePos = eyePos.xyz;\n"
            + "    gl_Position = uProjection * eyePos;\n"
            + "\n"
            + "    if (uLightingEnabled != 0) {\n"
            + "        vec3 n = uNormalMatrix * inNormal;\n"
            + "        if (uRescaleNormal != 0) {\n"
            + "            float lenSq = dot(n, n);\n"
            + "            if (lenSq > 1e-12) n *= inversesqrt(lenSq);\n"
            + "        }\n"
            + "        vec4 matColor = (uColorMaterialEnabled != 0) ? inColor : vec4(0.8, 0.8, 0.8, 1.0);\n"
            + "        vec3 matAmbient = (uColorMaterialEnabled != 0) ? inColor.rgb : vec3(0.2);\n"
            + "        vec3 accum = uLightModelAmbient.rgb * matAmbient;\n"
            + "        for (int i = 0; i < 8; i++) {\n"
            + "            if ((uLightEnabledMask & (1 << i)) != 0) {\n"
            + "                vec3 L = (uLightPos[i].w == 0.0) ? normalize(uLightPos[i].xyz) : normalize(uLightPos[i].xyz - eyePos.xyz);\n"
            + "                float nDotL = max(dot(n, L), 0.0);\n"
            + "                accum += matAmbient * uLightAmbient[i].rgb + matColor.rgb * uLightDiffuse[i].rgb * nDotL;\n"
            + "            }\n"
            + "        }\n"
            + "        vColor = vec4(clamp(accum, 0.0, 1.0), matColor.a);\n"
            + "    } else {\n"
            + "        vColor = inColor;\n"
            + "    }\n"
            + "\n"
            + "    vec4 rawTex0 = inUV0;\n"
            + "    if (uTexGenEnabledMask != 0) {\n"
            + "        rawTex0.x = computeTexGenCoord(0, uTexGenMode.x, uTexGenPlaneS, eyePos, inPosition, inUV0.x);\n"
            + "        rawTex0.y = computeTexGenCoord(1, uTexGenMode.y, uTexGenPlaneT, eyePos, inPosition, inUV0.y);\n"
            + "        rawTex0.z = computeTexGenCoord(2, uTexGenMode.z, uTexGenPlaneR, eyePos, inPosition, inUV0.z);\n"
            + "        rawTex0.w = computeTexGenCoord(3, uTexGenMode.w, uTexGenPlaneQ, eyePos, inPosition, inUV0.w);\n"
            + "    }\n"
            + "    vTex0 = uTexMatrix0 * rawTex0;\n"
            + "    vTex1 = (uTexMatrix1 * vec4(inUV1, 0.0, 1.0)).xy;\n"
            + "    vTex2 = (uTexMatrix2 * vec4(inUV2, 0.0, 1.0)).xy;\n"
            + "}\n";

    private static final String FRAG_SOURCE =
            "#version 410 core\n"
            + "#define SHADE_QUALIFIER %s\n"
            + "SHADE_QUALIFIER in vec4 vColor;\n"
            + "in vec4 vTex0;\n"
            + "in vec2 vTex1;\n"
            + "in vec2 vTex2;\n"
            + "in vec3 vEyePos;\n"
            + "\n"
            + "uniform sampler2D uSampler0;\n"
            + "uniform sampler2D uSampler1;\n"
            + "uniform sampler2D uSampler2;\n"
            + "\n"
            + "uniform int uTexEnabled0;\n"
            + "uniform int uTexEnabled1;\n"
            + "uniform int uTexEnabled2;\n"
            + "uniform int uTexBoundMask;\n"
            + "\n"
            + "uniform int uTexEnvMode[3];\n"
            + "uniform int uCombineRgb[3];\n"
            + "uniform int uCombineAlpha[3];\n"
            + "uniform ivec3 uSrcRgb[3];\n"
            + "uniform ivec3 uOpRgb[3];\n"
            + "uniform ivec3 uSrcAlpha[3];\n"
            + "uniform ivec3 uOpAlpha[3];\n"
            + "\n"
            + "uniform int uAlphaTestEnabled;\n"
            + "uniform int uAlphaTestFunc;\n"
            + "uniform float uAlphaTestRef;\n"
            + "\n"
            + "uniform int uFogEnabled;\n"
            + "uniform int uFogMode;\n"
            + "uniform float uFogDensity;\n"
            + "uniform float uFogStart;\n"
            + "uniform float uFogEnd;\n"
            + "uniform vec4 uFogColor;\n"
            + "uniform int uFogRadial;\n"
            + "\n"
            + "out vec4 fragColor;\n"
            + "\n"
            + "vec4 pickSourceColor(int src, vec4 prevVal, vec4 texVal, vec4 primary) {\n"
            + "    if (src == 5890) return texVal;\n"       // GL_TEXTURE
            + "    if (src == 34167) return primary;\n"     // GL_PRIMARY_COLOR
            + "    if (src == 34166) return vec4(0.0);\n"   // GL_CONSTANT
            + "    return prevVal;\n"                        // GL_PREVIOUS (34168)
            + "}\n"
            + "\n"
            + "vec3 pickRgbArg(int src, int op, vec4 prevVal, vec4 texVal, vec4 primary) {\n"
            + "    vec4 c = pickSourceColor(src, prevVal, texVal, primary);\n"
            + "    if (op == 769) return 1.0 - c.rgb;\n"    // GL_ONE_MINUS_SRC_COLOR
            + "    if (op == 770) return vec3(c.a);\n"      // GL_SRC_ALPHA
            + "    if (op == 771) return vec3(1.0 - c.a);\n"// GL_ONE_MINUS_SRC_ALPHA
            + "    return c.rgb;\n"                          // GL_SRC_COLOR (768)
            + "}\n"
            + "\n"
            + "float pickAlphaArg(int src, int op, vec4 prevVal, vec4 texVal, vec4 primary) {\n"
            + "    vec4 c = pickSourceColor(src, prevVal, texVal, primary);\n"
            + "    if (op == 771) return 1.0 - c.a;\n"       // GL_ONE_MINUS_SRC_ALPHA
            + "    return c.a;\n"                            // GL_SRC_ALPHA (770)
            + "}\n"
            + "\n"
            + "vec4 applyTexEnv(int unit, vec4 prevVal, vec4 texVal, vec4 primary) {\n"
            + "    int envMode = uTexEnvMode[unit];\n"
            + "    if (envMode == 8448) return prevVal * texVal;\n"                          // GL_MODULATE
            + "    if (envMode == 7681) return texVal;\n"                                     // GL_REPLACE
            + "    if (envMode == 8449) return vec4(mix(prevVal.rgb, texVal.rgb, texVal.a), prevVal.a);\n" // GL_DECAL
            + "    if (envMode == 260)  return vec4(clamp(prevVal.rgb + texVal.rgb, 0.0, 1.0), prevVal.a * texVal.a);\n" // GL_ADD
            + "    if (envMode == 3042) return vec4(prevVal.rgb * (1.0 - texVal.rgb), prevVal.a * texVal.a);\n" // GL_BLEND
            + "    if (envMode == 34160) {\n"                                                 // GL_COMBINE
            + "        vec3 a0 = pickRgbArg(uSrcRgb[unit].x, uOpRgb[unit].x, prevVal, texVal, primary);\n"
            + "        vec3 a1 = pickRgbArg(uSrcRgb[unit].y, uOpRgb[unit].y, prevVal, texVal, primary);\n"
            + "        vec3 a2 = pickRgbArg(uSrcRgb[unit].z, uOpRgb[unit].z, prevVal, texVal, primary);\n"
            + "        vec3 outRgb;\n"
            + "        int cRgb = uCombineRgb[unit];\n"
            + "        if (cRgb == 7681)       outRgb = a0;\n"
            + "        else if (cRgb == 34165) outRgb = a0 * a2 + a1 * (1.0 - a2);\n"
            + "        else if (cRgb == 260)   outRgb = clamp(a0 + a1, 0.0, 1.0);\n"
            + "        else                    outRgb = a0 * a1;\n"
            + "\n"
            + "        float s0 = pickAlphaArg(uSrcAlpha[unit].x, uOpAlpha[unit].x, prevVal, texVal, primary);\n"
            + "        float s1 = pickAlphaArg(uSrcAlpha[unit].y, uOpAlpha[unit].y, prevVal, texVal, primary);\n"
            + "        float s2 = pickAlphaArg(uSrcAlpha[unit].z, uOpAlpha[unit].z, prevVal, texVal, primary);\n"
            + "        float outA;\n"
            + "        int cAlpha = uCombineAlpha[unit];\n"
            + "        if (cAlpha == 7681)       outA = s0;\n"
            + "        else if (cAlpha == 34165) outA = s0 * s2 + s1 * (1.0 - s2);\n"
            + "        else if (cAlpha == 260)   outA = clamp(s0 + s1, 0.0, 1.0);\n"
            + "        else                    outA = s0 * s1;\n"
            + "        return vec4(outRgb, outA);\n"
            + "    }\n"
            + "    return prevVal * texVal;\n"
            + "}\n"
            + "\n"
            + "bool passesAlphaTest(float a) {\n"
            + "    if (uAlphaTestFunc == 512) return false;\n"            // GL_NEVER
            + "    if (uAlphaTestFunc == 513) return a < uAlphaTestRef;\n" // GL_LESS
            + "    if (uAlphaTestFunc == 514) return a == uAlphaTestRef;\n"// GL_EQUAL
            + "    if (uAlphaTestFunc == 515) return a <= uAlphaTestRef;\n"// GL_LEQUAL
            + "    if (uAlphaTestFunc == 516) return a > uAlphaTestRef;\n" // GL_GREATER
            + "    if (uAlphaTestFunc == 517) return a != uAlphaTestRef;\n"// GL_NOTEQUAL
            + "    if (uAlphaTestFunc == 518) return a >= uAlphaTestRef;\n"// GL_GEQUAL
            + "    return true;\n"                                          // GL_ALWAYS (519)
            + "}\n"
            + "\n"
            + "void main() {\n"
            + "    vec4 primary = vColor;\n"
            + "    vec4 color = primary;\n"
            + "\n"
            + "    if (uTexEnabled0 != 0) {\n"
            + "        vec2 uv0 = (abs(vTex0.w) > 1e-6) ? (vTex0.xy / vTex0.w) : vTex0.xy;\n"
            + "        vec4 t0 = ((uTexBoundMask & 1) != 0) ? texture(uSampler0, uv0) : vec4(1.0);\n"
            + "        color = applyTexEnv(0, color, t0, primary);\n"
            + "    }\n"
            + "    if (uTexEnabled1 != 0) {\n"
            + "        vec4 t1 = ((uTexBoundMask & 2) != 0) ? texture(uSampler1, vTex1) : vec4(1.0);\n"
            + "        color = applyTexEnv(1, color, t1, primary);\n"
            + "    }\n"
            + "    if (uTexEnabled2 != 0) {\n"
            + "        vec4 t2 = ((uTexBoundMask & 4) != 0) ? texture(uSampler2, vTex2) : vec4(1.0);\n"
            + "        color = applyTexEnv(2, color, t2, primary);\n"
            + "    }\n"
            + "\n"
            + "    if (uAlphaTestEnabled != 0 && !passesAlphaTest(color.a)) {\n"
            + "        discard;\n"
            + "    }\n"
            + "\n"
            + "    if (uFogEnabled != 0) {\n"
            + "        float dist = (uFogRadial != 0) ? length(vEyePos) : abs(vEyePos.z);\n"
            + "        float f = 1.0;\n"
            + "        if (uFogMode == 9729) {\n" // GL_LINEAR
            + "            f = (uFogEnd - dist) / max(uFogEnd - uFogStart, 1e-6);\n"
            + "        } else if (uFogMode == 2048) {\n" // GL_EXP
            + "            f = exp(-uFogDensity * dist);\n"
            + "        } else if (uFogMode == 2049) {\n" // GL_EXP2
            + "            float d = uFogDensity * dist;\n"
            + "            f = exp(-d * d);\n"
            + "        }\n"
            + "        color.rgb = mix(uFogColor.rgb, color.rgb, clamp(f, 0.0, 1.0));\n"
            + "    }\n"
            + "\n"
            + "    fragColor = color;\n"
            + "}\n";

    private ShaderProgram smoothProgram;
    private ShaderProgram flatProgram;
    private int dummyWhiteTexture;

    private final float[] mat4Scratch = new float[16];
    private final float[] mat3Scratch = new float[9];
    private final float[] lightScratch = new float[GlCoreState.MAX_LIGHTS * 4];

    public void init() {
        if (smoothProgram != null) {
            return;
        }
        smoothProgram = compileProgram("");
        flatProgram = compileProgram("flat");
        dummyWhiteTexture = createDummyWhiteTexture();
    }

    private static int createDummyWhiteTexture() {
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int texId = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
        ByteBuffer px = MemoryUtil.memAlloc(4);
        try {
            px.put((byte) 0xFF).put((byte) 0xFF).put((byte) 0xFF).put((byte) 0xFF).flip();
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, px);
        } finally {
            MemoryUtil.memFree(px);
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
        return texId;
    }

    public void bindAndUpload(GlCoreState state) {
        ensureCompleteSamplerUnits(state);
        ShaderProgram prog = (state.shadeModel == GlCoreState.GL_FLAT) ? flatProgram : smoothProgram;
        GL20.glUseProgram(prog.programId);

        // Matrices
        state.projection.readCurrent(mat4Scratch);
        prog.setMatrix4(prog.uProjection, mat4Scratch);

        state.modelView.readCurrent(mat4Scratch);
        prog.setMatrix4(prog.uModelView, mat4Scratch);

        if (state.lightingEnabled) {
            state.modelView.computeNormalMatrix(mat3Scratch);
            prog.setMatrix3(prog.uNormalMatrix, mat3Scratch);
        }

        state.textureMatrices[0].readCurrent(mat4Scratch);
        prog.setMatrix4(prog.uTexMatrix0, mat4Scratch);
        state.textureMatrices[1].readCurrent(mat4Scratch);
        prog.setMatrix4(prog.uTexMatrix1, mat4Scratch);
        state.textureMatrices[2].readCurrent(mat4Scratch);
        prog.setMatrix4(prog.uTexMatrix2, mat4Scratch);

        // Lighting
        prog.setInt(prog.uLightingEnabled, state.lightingEnabled ? 1 : 0);
        if (state.lightingEnabled) {
            prog.setInt(prog.uColorMaterialEnabled, state.colorMaterialEnabled ? 1 : 0);
            prog.setInt(prog.uRescaleNormal, (state.rescaleNormalEnabled || state.normalizeEnabled) ? 1 : 0);
            int lightMask = 0;
            for (int i = 0; i < GlCoreState.MAX_LIGHTS; i++) {
                if (state.lightEnabled[i]) {
                    lightMask |= (1 << i);
                }
            }
            prog.setInt(prog.uLightEnabledMask, lightMask);
            prog.setVec4(prog.uLightPos, flatten(state.lightPosition));
            prog.setVec4(prog.uLightDiffuse, flatten(state.lightDiffuse));
            prog.setVec4(prog.uLightAmbient, flatten(state.lightAmbient));
            prog.setVec4(prog.uLightModelAmbient, state.lightModelAmbient);
        }

        // TexGen
        int texGenMask = 0;
        for (int i = 0; i < 4; i++) {
            if (state.texGenEnabled[i]) {
                texGenMask |= (1 << i);
            }
        }
        prog.setInt(prog.uTexGenEnabledMask, texGenMask);
        if (texGenMask != 0) {
            GL20.glUniform4i(prog.uTexGenMode,
                    state.texGenMode[0], state.texGenMode[1], state.texGenMode[2], state.texGenMode[3]);
            prog.setVec4(prog.uTexGenPlaneS, selectTexGenPlane(state, 0));
            prog.setVec4(prog.uTexGenPlaneT, selectTexGenPlane(state, 1));
            prog.setVec4(prog.uTexGenPlaneR, selectTexGenPlane(state, 2));
            prog.setVec4(prog.uTexGenPlaneQ, selectTexGenPlane(state, 3));
        }

        // Textures & TexEnv
        prog.setInt(prog.uTexEnabled0, state.textureEnabled[0] ? 1 : 0);
        prog.setInt(prog.uTexEnabled1, state.textureEnabled[1] ? 1 : 0);
        prog.setInt(prog.uTexEnabled2, state.textureEnabled[2] ? 1 : 0);

        int boundMask = 0;
        for (int u = 0; u < 3; u++) {
            if (state.boundTextures2D[u] != 0) {
                boundMask |= (1 << u);
            }
        }
        prog.setInt(prog.uTexBoundMask, boundMask);

        for (int u = 0; u < 3; u++) {
            prog.setInt(prog.uTexEnvMode[u], state.texEnvMode[u]);
            if (state.texEnvMode[u] == GlCoreState.GL_COMBINE) {
                prog.setInt(prog.uCombineRgb[u], state.combineRgb[u]);
                prog.setInt(prog.uCombineAlpha[u], state.combineAlpha[u]);
                prog.setInt3(prog.uSrcRgb[u], state.srcRgb[u][0], state.srcRgb[u][1], state.srcRgb[u][2]);
                prog.setInt3(prog.uOpRgb[u], state.operandRgb[u][0], state.operandRgb[u][1], state.operandRgb[u][2]);
                prog.setInt3(prog.uSrcAlpha[u], state.srcAlpha[u][0], state.srcAlpha[u][1], state.srcAlpha[u][2]);
                prog.setInt3(prog.uOpAlpha[u], state.operandAlpha[u][0], state.operandAlpha[u][1], state.operandAlpha[u][2]);
            }
        }

        // Alpha test
        prog.setInt(prog.uAlphaTestEnabled, state.alphaTestEnabled ? 1 : 0);
        if (state.alphaTestEnabled) {
            prog.setInt(prog.uAlphaTestFunc, state.alphaTestFunc);
            prog.setFloat(prog.uAlphaTestRef, state.alphaTestRef);
        }

        // Fog
        prog.setInt(prog.uFogEnabled, state.fogEnabled ? 1 : 0);
        if (state.fogEnabled) {
            prog.setInt(prog.uFogMode, state.fogMode);
            prog.setFloat(prog.uFogDensity, state.fogDensity);
            prog.setFloat(prog.uFogStart, state.fogStart);
            prog.setFloat(prog.uFogEnd, state.fogEnd);
            prog.setVec4(prog.uFogColor, state.fogColor);
            prog.setInt(prog.uFogRadial, state.fogDistanceMode == GlCoreState.GL_EYE_RADIAL_NV ? 1 : 0);
        }
    }

    private float[] flatten(float[][] lights) {
        for (int i = 0; i < GlCoreState.MAX_LIGHTS; i++) {
            System.arraycopy(lights[i], 0, lightScratch, i * 4, 4);
        }
        return lightScratch;
    }

    private void ensureCompleteSamplerUnits(GlCoreState state) {
        if (dummyWhiteTexture == 0) {
            return;
        }
        boolean touchedUnit = false;
        for (int u = 0; u < 3; u++) {
            if (state.boundTextures2D[u] == 0 && state.glCachedBoundTextures2D[u] != dummyWhiteTexture) {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + u);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, dummyWhiteTexture);
                state.glCachedBoundTextures2D[u] = dummyWhiteTexture;
                touchedUnit = true;
            }
        }
        if (touchedUnit) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + state.activeTextureUnit);
        }
    }

    private static float[] selectTexGenPlane(GlCoreState state, int coord) {
        return (state.texGenMode[coord] == GlCoreState.GL_OBJECT_LINEAR)
                ? state.texGenObjectPlanes[coord]
                : state.texGenEyePlanes[coord];
    }

    private static ShaderProgram compileProgram(String shadeQualifier) {
        String vert = String.format(VERT_SOURCE, shadeQualifier);
        String frag = String.format(FRAG_SOURCE, shadeQualifier);

        int vs = compileStage(GL20.GL_VERTEX_SHADER, vert);
        int fs = compileStage(GL20.GL_FRAGMENT_SHADER, frag);

        int programId = GL20.glCreateProgram();
        GL20.glAttachShader(programId, vs);
        GL20.glAttachShader(programId, fs);

        GL20.glBindAttribLocation(programId, ATTR_POSITION, "inPosition");
        GL20.glBindAttribLocation(programId, ATTR_COLOR, "inColor");
        GL20.glBindAttribLocation(programId, ATTR_UV0, "inUV0");
        GL20.glBindAttribLocation(programId, ATTR_UV1, "inUV1");
        GL20.glBindAttribLocation(programId, ATTR_UV2, "inUV2");
        GL20.glBindAttribLocation(programId, ATTR_NORMAL, "inNormal");

        GL20.glLinkProgram(programId);
        if (GL20.glGetProgrami(programId, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(programId);
            throw new IllegalStateException("Failed to link Core 4.1 fixed-function emulation shader ("
                    + shadeQualifier + "): " + log);
        }
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);

        ShaderProgram sp = new ShaderProgram(programId);
        GL20.glUseProgram(programId);
        GL20.glUniform1i(GL20.glGetUniformLocation(programId, "uSampler0"), 0);
        GL20.glUniform1i(GL20.glGetUniformLocation(programId, "uSampler1"), 1);
        GL20.glUniform1i(GL20.glGetUniformLocation(programId, "uSampler2"), 2);
        GL20.glUseProgram(0);
        return sp;
    }

    private static int compileStage(int type, String src) {
        int shaderId = GL20.glCreateShader(type);
        GL20.glShaderSource(shaderId, src);
        GL20.glCompileShader(shaderId);
        if (GL20.glGetShaderi(shaderId, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shaderId);
            throw new IllegalStateException("Failed to compile Core 4.1 shader stage " + type + ": " + log);
        }
        return shaderId;
    }

    /**
     * Only uploads uniforms that changed. Vanilla draws thousands of chunk sections per frame with the same state, and
     * every call into the driver counts. Nobody else sets uniforms of these programs.
     */
    private static final class ShaderProgram {
        private final float[][] floatValues;
        private final int[][] intValues;

        final int programId;
        final int uProjection;
        final int uModelView;
        final int uNormalMatrix;
        final int uTexMatrix0;
        final int uTexMatrix1;
        final int uTexMatrix2;

        final int uLightingEnabled;
        final int uColorMaterialEnabled;
        final int uRescaleNormal;
        final int uLightEnabledMask;
        final int uLightPos;
        final int uLightDiffuse;
        final int uLightAmbient;
        final int uLightModelAmbient;

        final int uTexGenEnabledMask;
        final int uTexGenMode;
        final int uTexGenPlaneS;
        final int uTexGenPlaneT;
        final int uTexGenPlaneR;
        final int uTexGenPlaneQ;

        final int uTexEnabled0;
        final int uTexEnabled1;
        final int uTexEnabled2;
        final int uTexBoundMask;

        final int[] uTexEnvMode = new int[3];
        final int[] uCombineRgb = new int[3];
        final int[] uCombineAlpha = new int[3];
        final int[] uSrcRgb = new int[3];
        final int[] uOpRgb = new int[3];
        final int[] uSrcAlpha = new int[3];
        final int[] uOpAlpha = new int[3];

        final int uAlphaTestEnabled;
        final int uAlphaTestFunc;
        final int uAlphaTestRef;

        final int uFogEnabled;
        final int uFogMode;
        final int uFogDensity;
        final int uFogStart;
        final int uFogEnd;
        final int uFogColor;
        final int uFogRadial;

        ShaderProgram(int programId) {
            this.programId = programId;
            // Array elements have their own locations after the first one.
            int locations = 256;
            this.floatValues = new float[locations][];
            this.intValues = new int[locations][];
            this.uProjection = GL20.glGetUniformLocation(programId, "uProjection");
            this.uModelView = GL20.glGetUniformLocation(programId, "uModelView");
            this.uNormalMatrix = GL20.glGetUniformLocation(programId, "uNormalMatrix");
            this.uTexMatrix0 = GL20.glGetUniformLocation(programId, "uTexMatrix0");
            this.uTexMatrix1 = GL20.glGetUniformLocation(programId, "uTexMatrix1");
            this.uTexMatrix2 = GL20.glGetUniformLocation(programId, "uTexMatrix2");

            this.uLightingEnabled = GL20.glGetUniformLocation(programId, "uLightingEnabled");
            this.uColorMaterialEnabled = GL20.glGetUniformLocation(programId, "uColorMaterialEnabled");
            this.uRescaleNormal = GL20.glGetUniformLocation(programId, "uRescaleNormal");
            this.uLightEnabledMask = GL20.glGetUniformLocation(programId, "uLightEnabledMask");
            this.uLightPos = GL20.glGetUniformLocation(programId, "uLightPos[0]");
            this.uLightDiffuse = GL20.glGetUniformLocation(programId, "uLightDiffuse[0]");
            this.uLightAmbient = GL20.glGetUniformLocation(programId, "uLightAmbient[0]");
            this.uLightModelAmbient = GL20.glGetUniformLocation(programId, "uLightModelAmbient");

            this.uTexGenEnabledMask = GL20.glGetUniformLocation(programId, "uTexGenEnabledMask");
            this.uTexGenMode = GL20.glGetUniformLocation(programId, "uTexGenMode");
            this.uTexGenPlaneS = GL20.glGetUniformLocation(programId, "uTexGenPlaneS");
            this.uTexGenPlaneT = GL20.glGetUniformLocation(programId, "uTexGenPlaneT");
            this.uTexGenPlaneR = GL20.glGetUniformLocation(programId, "uTexGenPlaneR");
            this.uTexGenPlaneQ = GL20.glGetUniformLocation(programId, "uTexGenPlaneQ");

            this.uTexEnabled0 = GL20.glGetUniformLocation(programId, "uTexEnabled0");
            this.uTexEnabled1 = GL20.glGetUniformLocation(programId, "uTexEnabled1");
            this.uTexEnabled2 = GL20.glGetUniformLocation(programId, "uTexEnabled2");
            this.uTexBoundMask = GL20.glGetUniformLocation(programId, "uTexBoundMask");

            for (int u = 0; u < 3; u++) {
                this.uTexEnvMode[u] = GL20.glGetUniformLocation(programId, "uTexEnvMode[" + u + "]");
                this.uCombineRgb[u] = GL20.glGetUniformLocation(programId, "uCombineRgb[" + u + "]");
                this.uCombineAlpha[u] = GL20.glGetUniformLocation(programId, "uCombineAlpha[" + u + "]");
                this.uSrcRgb[u] = GL20.glGetUniformLocation(programId, "uSrcRgb[" + u + "]");
                this.uOpRgb[u] = GL20.glGetUniformLocation(programId, "uOpRgb[" + u + "]");
                this.uSrcAlpha[u] = GL20.glGetUniformLocation(programId, "uSrcAlpha[" + u + "]");
                this.uOpAlpha[u] = GL20.glGetUniformLocation(programId, "uOpAlpha[" + u + "]");
            }

            this.uAlphaTestEnabled = GL20.glGetUniformLocation(programId, "uAlphaTestEnabled");
            this.uAlphaTestFunc = GL20.glGetUniformLocation(programId, "uAlphaTestFunc");
            this.uAlphaTestRef = GL20.glGetUniformLocation(programId, "uAlphaTestRef");

            this.uFogEnabled = GL20.glGetUniformLocation(programId, "uFogEnabled");
            this.uFogMode = GL20.glGetUniformLocation(programId, "uFogMode");
            this.uFogDensity = GL20.glGetUniformLocation(programId, "uFogDensity");
            this.uFogStart = GL20.glGetUniformLocation(programId, "uFogStart");
            this.uFogEnd = GL20.glGetUniformLocation(programId, "uFogEnd");
            this.uFogColor = GL20.glGetUniformLocation(programId, "uFogColor");
            this.uFogRadial = GL20.glGetUniformLocation(programId, "uFogRadial");
        }

        private boolean changed(int location, float[] value) {
            if (location < 0) {
                return false;
            }
            float[] last = floatValues[location];
            if (last == null) {
                floatValues[location] = value.clone();
                return true;
            }
            if (Arrays.equals(last, value)) {
                return false;
            }
            System.arraycopy(value, 0, last, 0, value.length);
            return true;
        }

        private boolean changed(int location, int x, int y, int z, int w) {
            if (location < 0) {
                return false;
            }
            int[] last = intValues[location];
            if (last == null) {
                intValues[location] = new int[] {x, y, z, w};
                return true;
            }
            if (last[0] == x && last[1] == y && last[2] == z && last[3] == w) {
                return false;
            }
            last[0] = x;
            last[1] = y;
            last[2] = z;
            last[3] = w;
            return true;
        }

        void setMatrix4(int location, float[] value) {
            if (changed(location, value)) {
                GL20.glUniformMatrix4fv(location, false, value);
            }
        }

        void setMatrix3(int location, float[] value) {
            if (changed(location, value)) {
                GL20.glUniformMatrix3fv(location, false, value);
            }
        }

        void setVec4(int location, float[] value) {
            if (changed(location, value)) {
                GL20.glUniform4fv(location, value);
            }
        }

        void setFloat(int location, float value) {
            if (changed(location, Float.floatToRawIntBits(value), 0, 0, 0)) {
                GL20.glUniform1f(location, value);
            }
        }

        void setInt(int location, int value) {
            if (changed(location, value, 0, 0, 0)) {
                GL20.glUniform1i(location, value);
            }
        }

        void setInt3(int location, int x, int y, int z) {
            if (changed(location, x, y, z, 0)) {
                GL20.glUniform3i(location, x, y, z);
            }
        }
    }
}
