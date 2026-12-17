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
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Compiles and manages OpenGL 4.1 Core fixed-function emulation shaders.
 * <p>
 * One shader that can do everything is slow, because graphics cards run it for every pixel. So there is a program for
 * each combination of settings that the game uses, about thirty. All integers are constants there, which lets the driver
 * throw away everything that isn't needed.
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
            + "%s"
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
            + "uniform vec4 uLightPos[8];\n"
            + "uniform vec4 uLightDiffuse[8];\n"
            + "uniform vec4 uLightAmbient[8];\n"
            + "uniform vec4 uLightModelAmbient;\n"
            + "\n"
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
            + "%s"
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
            + "\n"
            + "\n"
            + "uniform float uAlphaTestRef;\n"
            + "\n"
            + "uniform float uFogDensity;\n"
            + "uniform float uFogStart;\n"
            + "uniform float uFogEnd;\n"
            + "uniform vec4 uFogColor;\n"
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
            + "        vec4 t0 = texture(uSampler0, uv0);\n"
            + "        color = applyTexEnv(0, color, t0, primary);\n"
            + "    }\n"
            + "    if (uTexEnabled1 != 0) {\n"
            + "        vec4 t1 = texture(uSampler1, vTex1);\n"
            + "        color = applyTexEnv(1, color, t1, primary);\n"
            + "    }\n"
            + "    if (uTexEnabled2 != 0) {\n"
            + "        vec4 t2 = texture(uSampler2, vTex2);\n"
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

    /** How many numbers {@link #collectSettings} writes. */
    private static final int SETTINGS = 15 + 3 * 16;

    private final Map<IntBuffer, ShaderProgram> programs = new HashMap<>();
    private final int[] settings = new int[SETTINGS];
    private final int[] lastSettings = new int[SETTINGS];
    private ShaderProgram lastProgram;
    private int dummyWhiteTexture;

    private final float[] mat4Scratch = new float[16];
    private final float[] mat3Scratch = new float[9];
    private final float[] lightScratch = new float[GlCoreState.MAX_LIGHTS * 4];

    public void init() {
        if (dummyWhiteTexture != 0) {
            return;
        }
        dummyWhiteTexture = createDummyWhiteTexture();
        // Nothing draws with exactly this. It's here to fail early if the driver doesn't like the shaders.
        selectProgram(new GlCoreState());
    }

    private ShaderProgram selectProgram(GlCoreState state) {
        collectSettings(state, settings);
        if (lastProgram != null && Arrays.equals(settings, lastSettings)) {
            return lastProgram;
        }
        ShaderProgram program = programs.get(IntBuffer.wrap(settings));
        if (program == null) {
            int[] key = settings.clone();
            program = compileProgram(writeConstants(key));
            programs.put(IntBuffer.wrap(key), program);
        }
        System.arraycopy(settings, 0, lastSettings, 0, SETTINGS);
        lastProgram = program;
        return program;
    }

    /** Settings that make no difference at the moment are always 0, so that there are no two programs that do the same. */
    private static void collectSettings(GlCoreState state, int[] out) {
        Arrays.fill(out, 0);
        out[0] = state.shadeModel == GlCoreState.GL_FLAT ? 1 : 0;

        if (state.lightingEnabled) {
            out[1] = 1;
            out[2] = state.colorMaterialEnabled ? 1 : 0;
            out[3] = state.rescaleNormalEnabled || state.normalizeEnabled ? 1 : 0;
            for (int i = 0; i < GlCoreState.MAX_LIGHTS; i++) {
                out[4] |= state.lightEnabled[i] ? 1 << i : 0;
            }
        }

        for (int i = 0; i < 4; i++) {
            if (state.texGenEnabled[i]) {
                out[5] |= 1 << i;
                out[6 + i] = state.texGenMode[i];
            }
        }

        if (state.alphaTestEnabled && state.alphaTestFunc != GlCoreState.GL_ALWAYS) {
            out[10] = 1;
            out[11] = state.alphaTestFunc;
        }

        if (state.fogEnabled) {
            out[12] = 1;
            out[13] = state.fogMode;
            out[14] = state.fogDistanceMode == GlCoreState.GL_EYE_RADIAL_NV ? 1 : 0;
        }

        for (int unit = 0, i = 15; unit < 3; unit++, i += 16) {
            if (!state.textureEnabled[unit]) {
                continue;
            }
            out[i] = 1;
            out[i + 1] = state.texEnvMode[unit];
            if (state.texEnvMode[unit] == GlCoreState.GL_COMBINE) {
                out[i + 2] = state.combineRgb[unit];
                out[i + 3] = state.combineAlpha[unit];
                System.arraycopy(state.srcRgb[unit], 0, out, i + 4, 3);
                System.arraycopy(state.operandRgb[unit], 0, out, i + 7, 3);
                System.arraycopy(state.srcAlpha[unit], 0, out, i + 10, 3);
                System.arraycopy(state.operandAlpha[unit], 0, out, i + 13, 3);
            }
        }
    }

    private static String writeConstants(int[] settings) {
        StringBuilder out = new StringBuilder();
        out.append("#define SHADE_QUALIFIER ").append(settings[0] != 0 ? "flat" : "").append('\n');
        String[] names = {"uLightingEnabled", "uColorMaterialEnabled", "uRescaleNormal", "uLightEnabledMask", "uTexGenEnabledMask"};
        for (int i = 0; i < names.length; i++) {
            writeConstant(out, names[i], settings[1 + i]);
        }
        out.append("const ivec4 uTexGenMode = ivec4(").append(settings[6]).append(", ").append(settings[7]).append(", ")
                .append(settings[8]).append(", ").append(settings[9]).append(");\n");
        names = new String[] {"uAlphaTestEnabled", "uAlphaTestFunc", "uFogEnabled", "uFogMode", "uFogRadial"};
        for (int i = 0; i < names.length; i++) {
            writeConstant(out, names[i], settings[10 + i]);
        }
        for (int unit = 0; unit < 3; unit++) {
            writeConstant(out, "uTexEnabled" + unit, settings[15 + unit * 16]);
        }
        names = new String[] {"uTexEnvMode", "uCombineRgb", "uCombineAlpha"};
        for (int i = 0; i < names.length; i++) {
            out.append("const int ").append(names[i]).append("[3] = int[3](").append(settings[16 + i]).append(", ")
                    .append(settings[32 + i]).append(", ").append(settings[48 + i]).append(");\n");
        }
        names = new String[] {"uSrcRgb", "uOpRgb", "uSrcAlpha", "uOpAlpha"};
        for (int i = 0; i < names.length; i++) {
            out.append("const ivec3 ").append(names[i]).append("[3] = ivec3[3](");
            for (int unit = 0; unit < 3; unit++) {
                int at = 19 + unit * 16 + i * 3;
                out.append(unit == 0 ? "" : ", ").append("ivec3(").append(settings[at]).append(", ").append(settings[at + 1])
                        .append(", ").append(settings[at + 2]).append(')');
            }
            out.append(");\n");
        }
        return out.toString();
    }

    private static void writeConstant(StringBuilder out, String name, int value) {
        out.append("const int ").append(name).append(" = ").append(value).append(";\n");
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
        ShaderProgram prog = selectProgram(state);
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

        if (state.lightingEnabled) {
            prog.setVec4(prog.uLightPos, flatten(state.lightPosition));
            prog.setVec4(prog.uLightDiffuse, flatten(state.lightDiffuse));
            prog.setVec4(prog.uLightAmbient, flatten(state.lightAmbient));
            prog.setVec4(prog.uLightModelAmbient, state.lightModelAmbient);
        }

        prog.setVec4(prog.uTexGenPlaneS, selectTexGenPlane(state, 0));
        prog.setVec4(prog.uTexGenPlaneT, selectTexGenPlane(state, 1));
        prog.setVec4(prog.uTexGenPlaneR, selectTexGenPlane(state, 2));
        prog.setVec4(prog.uTexGenPlaneQ, selectTexGenPlane(state, 3));

        if (state.alphaTestEnabled) {
            prog.setFloat(prog.uAlphaTestRef, state.alphaTestRef);
        }

        if (state.fogEnabled) {
            prog.setFloat(prog.uFogDensity, state.fogDensity);
            prog.setFloat(prog.uFogStart, state.fogStart);
            prog.setFloat(prog.uFogEnd, state.fogEnd);
            prog.setVec4(prog.uFogColor, state.fogColor);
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

    private static ShaderProgram compileProgram(String constants) {
        String vert = String.format(VERT_SOURCE, constants);
        String frag = String.format(FRAG_SOURCE, constants);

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
                    + constants + "): " + log);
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

        final int uLightPos;
        final int uLightDiffuse;
        final int uLightAmbient;
        final int uLightModelAmbient;

        final int uTexGenPlaneS;
        final int uTexGenPlaneT;
        final int uTexGenPlaneR;
        final int uTexGenPlaneQ;

        final int uAlphaTestRef;

        final int uFogDensity;
        final int uFogStart;
        final int uFogEnd;
        final int uFogColor;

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

            this.uLightPos = GL20.glGetUniformLocation(programId, "uLightPos[0]");
            this.uLightDiffuse = GL20.glGetUniformLocation(programId, "uLightDiffuse[0]");
            this.uLightAmbient = GL20.glGetUniformLocation(programId, "uLightAmbient[0]");
            this.uLightModelAmbient = GL20.glGetUniformLocation(programId, "uLightModelAmbient");

            this.uTexGenPlaneS = GL20.glGetUniformLocation(programId, "uTexGenPlaneS");
            this.uTexGenPlaneT = GL20.glGetUniformLocation(programId, "uTexGenPlaneT");
            this.uTexGenPlaneR = GL20.glGetUniformLocation(programId, "uTexGenPlaneR");
            this.uTexGenPlaneQ = GL20.glGetUniformLocation(programId, "uTexGenPlaneQ");

            this.uAlphaTestRef = GL20.glGetUniformLocation(programId, "uAlphaTestRef");

            this.uFogDensity = GL20.glGetUniformLocation(programId, "uFogDensity");
            this.uFogStart = GL20.glGetUniformLocation(programId, "uFogStart");
            this.uFogEnd = GL20.glGetUniformLocation(programId, "uFogEnd");
            this.uFogColor = GL20.glGetUniformLocation(programId, "uFogColor");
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
    }
}
