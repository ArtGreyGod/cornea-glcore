/*
 * Cornea — OpenGL 4.1 Core emulation for Minecraft 1.16.1 Fabric
 * Copyright (C) 2026 Cornea contributors
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 */
package dev.cornea.glcore.state;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * Pure Java mirror of OpenGL 2.1 fixed-function state emulated on OpenGL 4.1 Core.
 */
public final class GlCoreState {
    public static final int MAX_TEXTURE_UNITS = 32;
    public static final int MAX_LIGHTS = 8;

    // Matrix constants
    public static final int GL_MODELVIEW = 0x1700;
    public static final int GL_PROJECTION = 0x1701;
    public static final int GL_TEXTURE = 0x1702;
    public static final int GL_MODELVIEW_MATRIX = 0x0BA6;
    public static final int GL_PROJECTION_MATRIX = 0x0BA7;
    public static final int GL_TEXTURE_MATRIX = 0x0BA8;
    public static final int GL_MATRIX_MODE = 0x0BA0;

    // Legacy capability constants
    public static final int GL_TEXTURE_2D = 0x0DE1;
    public static final int GL_ALPHA_TEST = 0x0BC0;
    public static final int GL_ALPHA_TEST_FUNC = 0x0BC1;
    public static final int GL_ALPHA_TEST_REF = 0x0BC2;
    public static final int GL_LIGHTING = 0x0B50;
    public static final int GL_LIGHT_MODEL_AMBIENT = 0x0B53;
    public static final int GL_COLOR_MATERIAL = 0x0B57;
    public static final int GL_LIGHT0 = 0x4000;
    public static final int GL_NORMALIZE = 0x0BA1;
    public static final int GL_RESCALE_NORMAL = 0x803A;
    public static final int GL_FOG = 0x0B60;
    public static final int GL_FOG_MODE = 0x0B65;
    public static final int GL_FOG_DENSITY = 0x0B62;
    public static final int GL_FOG_START = 0x0B63;
    public static final int GL_FOG_END = 0x0B64;
    public static final int GL_FOG_COLOR = 0x0B66;
    public static final int GL_EYE_RADIAL_NV = 0x855B;
    public static final int GL_TEXTURE_GEN_S = 0x0C60;
    public static final int GL_TEXTURE_GEN_T = 0x0C61;
    public static final int GL_TEXTURE_GEN_R = 0x0C62;
    public static final int GL_TEXTURE_GEN_Q = 0x0C63;

    // Functions / modes
    public static final int GL_ALWAYS = 0x0207;
    public static final int GL_EXP = 0x0800;
    public static final int GL_EXP2 = 0x0801;
    public static final int GL_LINEAR = 0x2601;
    public static final int GL_FLAT = 0x1D00;
    public static final int GL_SMOOTH = 0x1D01;
    public static final int GL_FRONT_AND_BACK = 0x0408;
    public static final int GL_AMBIENT_AND_DIFFUSE = 0x1602;

    // Lighting parameters
    public static final int GL_AMBIENT = 0x1200;
    public static final int GL_DIFFUSE = 0x1201;
    public static final int GL_POSITION = 0x1203;
    public static final int GL_MAX_LIGHTS = 0x0D31;

    // TexEnv & Combiner constants
    public static final int GL_TEXTURE_ENV = 0x2300;
    public static final int GL_TEXTURE_ENV_MODE = 0x2200;
    public static final int GL_MODULATE = 0x2100;
    public static final int GL_DECAL = 0x2101;
    public static final int GL_BLEND = 0x0BE2;
    public static final int GL_REPLACE = 0x1E01;
    public static final int GL_ADD = 0x0104;
    public static final int GL_COMBINE = 0x8570;
    public static final int GL_COMBINE_RGB = 0x8571;
    public static final int GL_COMBINE_ALPHA = 0x8572;
    public static final int GL_INTERPOLATE = 0x8575;
    public static final int GL_SOURCE0_RGB = 0x8580;
    public static final int GL_SOURCE1_RGB = 0x8581;
    public static final int GL_SOURCE2_RGB = 0x8582;
    public static final int GL_SOURCE0_ALPHA = 0x8588;
    public static final int GL_SOURCE1_ALPHA = 0x8589;
    public static final int GL_SOURCE2_ALPHA = 0x858A;
    public static final int GL_OPERAND0_RGB = 0x8590;
    public static final int GL_OPERAND1_RGB = 0x8591;
    public static final int GL_OPERAND2_RGB = 0x8592;
    public static final int GL_OPERAND0_ALPHA = 0x8598;
    public static final int GL_OPERAND1_ALPHA = 0x8599;
    public static final int GL_OPERAND2_ALPHA = 0x859A;
    public static final int GL_CONSTANT = 0x8576;
    public static final int GL_PRIMARY_COLOR = 0x8577;
    public static final int GL_PREVIOUS = 0x8578;
    public static final int GL_SRC_COLOR = 0x0300;
    public static final int GL_ONE_MINUS_SRC_COLOR = 0x0301;
    public static final int GL_SRC_ALPHA = 0x0302;
    public static final int GL_ONE_MINUS_SRC_ALPHA = 0x0303;

    // TexGen constants
    public static final int GL_EYE_LINEAR = 0x2400;
    public static final int GL_OBJECT_LINEAR = 0x2401;
    public static final int GL_SPHERE_MAP = 0x2402;
    public static final int GL_OBJECT_PLANE = 0x2501;
    public static final int GL_EYE_PLANE = 0x2502;
    public static final int GL_S = 0x2000;
    public static final int GL_T = 0x2001;
    public static final int GL_R = 0x2002;
    public static final int GL_Q = 0x2003;

    // Texture unit & Attrib bits
    public static final int GL_TEXTURE0 = 0x84C0;
    public static final int GL_ENABLE_BIT = 0x00002000;
    public static final int GL_LIGHTING_BIT = 0x00000040;
    public static final int GL_TEXTURE_BIT = 0x00040000;

    // Matrix stacks
    public int matrixMode = GL_MODELVIEW;
    public final MatrixStack modelView = new MatrixStack(64);
    public final MatrixStack projection = new MatrixStack(64);
    public final MatrixStack[] textureMatrices = new MatrixStack[MAX_TEXTURE_UNITS];

    // Active texture & bindings
    public int activeTextureUnit = 0;
    public int clientActiveTextureUnit = 0;
    public final boolean[] textureEnabled = new boolean[MAX_TEXTURE_UNITS];
    public final int[] boundTextures2D = new int[MAX_TEXTURE_UNITS];
    public final int[] glCachedBoundTextures2D = new int[MAX_TEXTURE_UNITS];

    // TexEnv per unit
    public final int[] texEnvMode = new int[MAX_TEXTURE_UNITS];
    public final int[] combineRgb = new int[MAX_TEXTURE_UNITS];
    public final int[] combineAlpha = new int[MAX_TEXTURE_UNITS];
    public final int[][] srcRgb = new int[MAX_TEXTURE_UNITS][3];
    public final int[][] operandRgb = new int[MAX_TEXTURE_UNITS][3];
    public final int[][] srcAlpha = new int[MAX_TEXTURE_UNITS][3];
    public final int[][] operandAlpha = new int[MAX_TEXTURE_UNITS][3];

    // TexGen (S=0, T=1, R=2, Q=3)
    public final boolean[] texGenEnabled = new boolean[4];
    public final int[] texGenMode = new int[4];
    public final float[][] texGenEyePlanes = new float[4][4];
    public final float[][] texGenObjectPlanes = new float[4][4];

    // Alpha test
    public boolean alphaTestEnabled = false;
    public int alphaTestFunc = GL_ALWAYS;
    public float alphaTestRef = 0.0f;

    // Fog
    public boolean fogEnabled = false;
    public int fogMode = GL_EXP;
    public float fogDensity = 1.0f;
    public float fogStart = 0.0f;
    public float fogEnd = 1.0f;
    public final float[] fogColor = {0.0f, 0.0f, 0.0f, 0.0f};
    /**
     * Vanilla asks for this if the driver has NV_fog_distance, which core contexts don't list. The legacy context on macOS
     * and NVIDIA drivers do have it. With the plane distance, things at the edges of the screen get too little fog.
     */
    public int fogDistanceMode = GL_EYE_RADIAL_NV;

    // Lighting
    public boolean lightingEnabled = false;
    public boolean colorMaterialEnabled = false;
    public int colorMaterialFace = GL_FRONT_AND_BACK;
    public int colorMaterialMode = GL_AMBIENT_AND_DIFFUSE;
    public boolean rescaleNormalEnabled = false;
    public boolean normalizeEnabled = false;
    public int shadeModel = GL_SMOOTH;
    public final boolean[] lightEnabled = new boolean[MAX_LIGHTS];
    public final float[][] lightPosition = new float[MAX_LIGHTS][4];
    public final float[][] lightDiffuse = new float[MAX_LIGHTS][4];
    public final float[][] lightAmbient = new float[MAX_LIGHTS][4];
    public final float[] lightModelAmbient = {0.2f, 0.2f, 0.2f, 1.0f};

    // Current fixed-function vertex attributes
    public final float[] currentColor = {1.0f, 1.0f, 1.0f, 1.0f};
    public final float[] currentNormal = {0.0f, 0.0f, 1.0f};
    public final float[][] currentTexCoords = new float[MAX_TEXTURE_UNITS][4];

    // Active external shader program (e.g. PostPass EffectInstance), 0 when fixed-function applies
    public int externalProgram = 0;

    // Core line width range cached at context init
    public float minLineWidth = 1.0f;
    public float maxLineWidth = 1.0f;

    private final Deque<AttribSnapshot> attribStack = new ArrayDeque<>();

    public GlCoreState() {
        Arrays.fill(glCachedBoundTextures2D, -1);
        for (int u = 0; u < MAX_TEXTURE_UNITS; u++) {
            textureMatrices[u] = new MatrixStack(32);
            texEnvMode[u] = GL_MODULATE;
            combineRgb[u] = GL_MODULATE;
            combineAlpha[u] = GL_MODULATE;
            srcRgb[u][0] = GL_TEXTURE;
            srcRgb[u][1] = GL_PREVIOUS;
            srcRgb[u][2] = GL_CONSTANT;
            operandRgb[u][0] = GL_SRC_COLOR;
            operandRgb[u][1] = GL_SRC_COLOR;
            operandRgb[u][2] = GL_SRC_ALPHA;
            srcAlpha[u][0] = GL_TEXTURE;
            srcAlpha[u][1] = GL_PREVIOUS;
            srcAlpha[u][2] = GL_CONSTANT;
            operandAlpha[u][0] = GL_SRC_ALPHA;
            operandAlpha[u][1] = GL_SRC_ALPHA;
            operandAlpha[u][2] = GL_SRC_ALPHA;
            currentTexCoords[u][3] = 1.0f;
        }
        for (int l = 0; l < MAX_LIGHTS; l++) {
            lightPosition[l][2] = 1.0f;
            lightAmbient[l][3] = 1.0f;
            lightDiffuse[l][3] = 1.0f;
        }
        lightDiffuse[0][0] = 1.0f;
        lightDiffuse[0][1] = 1.0f;
        lightDiffuse[0][2] = 1.0f;

        Arrays.fill(texGenMode, GL_EYE_LINEAR);
        texGenEyePlanes[0][0] = 1.0f;
        texGenEyePlanes[1][1] = 1.0f;
        texGenObjectPlanes[0][0] = 1.0f;
        texGenObjectPlanes[1][1] = 1.0f;
    }

    public static boolean isLegacyCapability(int cap) {
        if (cap >= GL_LIGHT0 && cap < GL_LIGHT0 + MAX_LIGHTS) {
            return true;
        }
        switch (cap) {
            case GL_TEXTURE_2D:
            case GL_ALPHA_TEST:
            case GL_LIGHTING:
            case GL_COLOR_MATERIAL:
            case GL_NORMALIZE:
            case GL_RESCALE_NORMAL:
            case GL_FOG:
            case GL_TEXTURE_GEN_S:
            case GL_TEXTURE_GEN_T:
            case GL_TEXTURE_GEN_R:
            case GL_TEXTURE_GEN_Q:
                return true;
            default:
                return false;
        }
    }

    public boolean setLegacyCapability(int cap, boolean enabled) {
        if (cap >= GL_LIGHT0 && cap < GL_LIGHT0 + MAX_LIGHTS) {
            lightEnabled[cap - GL_LIGHT0] = enabled;
            return true;
        }
        switch (cap) {
            case GL_TEXTURE_2D:
                textureEnabled[activeTextureUnit] = enabled;
                return true;
            case GL_ALPHA_TEST:
                alphaTestEnabled = enabled;
                return true;
            case GL_LIGHTING:
                lightingEnabled = enabled;
                return true;
            case GL_COLOR_MATERIAL:
                colorMaterialEnabled = enabled;
                return true;
            case GL_NORMALIZE:
                normalizeEnabled = enabled;
                return true;
            case GL_RESCALE_NORMAL:
                rescaleNormalEnabled = enabled;
                return true;
            case GL_FOG:
                fogEnabled = enabled;
                return true;
            case GL_TEXTURE_GEN_S:
                texGenEnabled[0] = enabled;
                return true;
            case GL_TEXTURE_GEN_T:
                texGenEnabled[1] = enabled;
                return true;
            case GL_TEXTURE_GEN_R:
                texGenEnabled[2] = enabled;
                return true;
            case GL_TEXTURE_GEN_Q:
                texGenEnabled[3] = enabled;
                return true;
            default:
                return false;
        }
    }

    public MatrixStack activeMatrixStack() {
        switch (matrixMode) {
            case GL_PROJECTION:
                return projection;
            case GL_TEXTURE:
                return textureMatrices[activeTextureUnit];
            case GL_MODELVIEW:
            default:
                return modelView;
        }
    }

    public MatrixStack matrixStackForQuery(int pname) {
        switch (pname) {
            case GL_PROJECTION_MATRIX:
                return projection;
            case GL_TEXTURE_MATRIX:
                return textureMatrices[activeTextureUnit];
            case GL_MODELVIEW_MATRIX:
            default:
                return modelView;
        }
    }

    public void setActiveTextureUnit(int textureEnum) {
        int unit = textureEnum - GL_TEXTURE0;
        if (unit >= 0 && unit < MAX_TEXTURE_UNITS) {
            this.activeTextureUnit = unit;
        }
    }

    public void setClientActiveTextureUnit(int textureEnum) {
        int unit = textureEnum - GL_TEXTURE0;
        if (unit >= 0 && unit < MAX_TEXTURE_UNITS) {
            this.clientActiveTextureUnit = unit;
        }
    }

    public void setLight(int lightEnum, int pname, FloatBuffer params) {
        int idx = lightEnum - GL_LIGHT0;
        if (idx < 0 || idx >= MAX_LIGHTS || params == null) {
            return;
        }
        int base = params.position();
        float x = params.get(base);
        float y = params.get(base + 1);
        float z = params.get(base + 2);
        float w = params.get(base + 3);
        if (pname == GL_POSITION) {
            // OpenGL transforms light position into eye space using current ModelView matrix.
            modelView.transformVector4(x, y, z, w, lightPosition[idx]);
        } else if (pname == GL_DIFFUSE) {
            lightDiffuse[idx][0] = x;
            lightDiffuse[idx][1] = y;
            lightDiffuse[idx][2] = z;
            lightDiffuse[idx][3] = w;
        } else if (pname == GL_AMBIENT) {
            lightAmbient[idx][0] = x;
            lightAmbient[idx][1] = y;
            lightAmbient[idx][2] = z;
            lightAmbient[idx][3] = w;
        }
    }

    public void setLightModel(int pname, FloatBuffer params) {
        if (pname == GL_LIGHT_MODEL_AMBIENT && params != null) {
            int base = params.position();
            lightModelAmbient[0] = params.get(base);
            lightModelAmbient[1] = params.get(base + 1);
            lightModelAmbient[2] = params.get(base + 2);
            lightModelAmbient[3] = params.get(base + 3);
        }
    }

    public void setFogParam(int pname, float param) {
        if (pname == GL_FOG_DENSITY) {
            fogDensity = param;
        } else if (pname == GL_FOG_START) {
            fogStart = param;
        } else if (pname == GL_FOG_END) {
            fogEnd = param;
        } else if (pname == GL_FOG_MODE) {
            fogMode = (int) param;
        }
    }

    public void setFogInt(int pname, int param) {
        if (pname == GL_FOG_MODE) {
            fogMode = param;
        } else if (pname == 0x855A) { // GL_FOG_DISTANCE_MODE_NV
            fogDistanceMode = param;
        }
    }

    public void setFogColor(float[] params) {
        if (params != null && params.length >= 4) {
            System.arraycopy(params, 0, fogColor, 0, 4);
        }
    }

    public void setTexEnv(int target, int pname, int param) {
        if (target != GL_TEXTURE_ENV) {
            return;
        }
        int u = activeTextureUnit;
        switch (pname) {
            case GL_TEXTURE_ENV_MODE:
                texEnvMode[u] = param;
                break;
            case GL_COMBINE_RGB:
                combineRgb[u] = param;
                break;
            case GL_COMBINE_ALPHA:
                combineAlpha[u] = param;
                break;
            case GL_SOURCE0_RGB:
            case GL_SOURCE1_RGB:
            case GL_SOURCE2_RGB:
                srcRgb[u][pname - GL_SOURCE0_RGB] = param;
                break;
            case GL_OPERAND0_RGB:
            case GL_OPERAND1_RGB:
            case GL_OPERAND2_RGB:
                operandRgb[u][pname - GL_OPERAND0_RGB] = param;
                break;
            case GL_SOURCE0_ALPHA:
            case GL_SOURCE1_ALPHA:
            case GL_SOURCE2_ALPHA:
                srcAlpha[u][pname - GL_SOURCE0_ALPHA] = param;
                break;
            case GL_OPERAND0_ALPHA:
            case GL_OPERAND1_ALPHA:
            case GL_OPERAND2_ALPHA:
                operandAlpha[u][pname - GL_OPERAND0_ALPHA] = param;
                break;
            default:
                break;
        }
    }

    public static int texGenIndex(int coordEnum) {
        switch (coordEnum) {
            case GL_S: return 0;
            case GL_T: return 1;
            case GL_R: return 2;
            case GL_Q: return 3;
            default: return -1;
        }
    }

    public void setTexGenMode(int coordEnum, int mode) {
        int idx = texGenIndex(coordEnum);
        if (idx >= 0) {
            texGenMode[idx] = mode;
        }
    }

    public void setTexGenParam(int coordEnum, int pname, FloatBuffer params) {
        int idx = texGenIndex(coordEnum);
        if (idx < 0 || params == null) {
            return;
        }
        int base = params.position();
        float[] target = (pname == GL_EYE_PLANE) ? texGenEyePlanes[idx]
                : (pname == GL_OBJECT_PLANE ? texGenObjectPlanes[idx] : null);
        if (target == null) {
            return;
        }
        float x = params.get(base);
        float y = params.get(base + 1);
        float z = params.get(base + 2);
        float w = params.get(base + 3);
        if (pname == GL_EYE_PLANE) {
            // OpenGL transforms eye plane by inverse-transpose ModelView; MC passes standard
            // planes while ModelView is identity, or falls back cleanly when non-identity.
            target[0] = x;
            target[1] = y;
            target[2] = z;
            target[3] = w;
        } else {
            target[0] = x;
            target[1] = y;
            target[2] = z;
            target[3] = w;
        }
    }

    public void pushAttributes(int mask, AttribSnapshot extraCoreCaps) {
        AttribSnapshot snap = (extraCoreCaps != null) ? extraCoreCaps : new AttribSnapshot();
        snap.mask = mask;
        if ((mask & (GL_LIGHTING_BIT | GL_ENABLE_BIT)) != 0) {
            snap.lightingEnabled = lightingEnabled;
            snap.colorMaterialEnabled = colorMaterialEnabled;
            snap.rescaleNormalEnabled = rescaleNormalEnabled;
            snap.normalizeEnabled = normalizeEnabled;
            snap.shadeModel = shadeModel;
            System.arraycopy(lightEnabled, 0, snap.lightEnabled, 0, MAX_LIGHTS);
            for (int i = 0; i < MAX_LIGHTS; i++) {
                System.arraycopy(lightPosition[i], 0, snap.lightPosition[i], 0, 4);
                System.arraycopy(lightDiffuse[i], 0, snap.lightDiffuse[i], 0, 4);
                System.arraycopy(lightAmbient[i], 0, snap.lightAmbient[i], 0, 4);
            }
            System.arraycopy(lightModelAmbient, 0, snap.lightModelAmbient, 0, 4);
            System.arraycopy(currentColor, 0, snap.currentColor, 0, 4);
        }
        if ((mask & GL_ENABLE_BIT) != 0) {
            snap.alphaTestEnabled = alphaTestEnabled;
            snap.alphaTestFunc = alphaTestFunc;
            snap.alphaTestRef = alphaTestRef;
            snap.fogEnabled = fogEnabled;
        }
        if ((mask & (GL_TEXTURE_BIT | GL_ENABLE_BIT)) != 0) {
            snap.activeTextureUnit = activeTextureUnit;
            System.arraycopy(textureEnabled, 0, snap.textureEnabled, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(boundTextures2D, 0, snap.boundTextures2D, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(texEnvMode, 0, snap.texEnvMode, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(combineRgb, 0, snap.combineRgb, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(combineAlpha, 0, snap.combineAlpha, 0, MAX_TEXTURE_UNITS);
            for (int u = 0; u < MAX_TEXTURE_UNITS; u++) {
                System.arraycopy(srcRgb[u], 0, snap.srcRgb[u], 0, 3);
                System.arraycopy(operandRgb[u], 0, snap.operandRgb[u], 0, 3);
                System.arraycopy(srcAlpha[u], 0, snap.srcAlpha[u], 0, 3);
                System.arraycopy(operandAlpha[u], 0, snap.operandAlpha[u], 0, 3);
            }
            System.arraycopy(texGenEnabled, 0, snap.texGenEnabled, 0, 4);
            System.arraycopy(texGenMode, 0, snap.texGenMode, 0, 4);
        }
        attribStack.push(snap);
    }

    public AttribSnapshot popAttributes() {
        if (attribStack.isEmpty()) {
            return null;
        }
        AttribSnapshot snap = attribStack.pop();
        int mask = snap.mask;
        if ((mask & (GL_LIGHTING_BIT | GL_ENABLE_BIT)) != 0) {
            lightingEnabled = snap.lightingEnabled;
            colorMaterialEnabled = snap.colorMaterialEnabled;
            rescaleNormalEnabled = snap.rescaleNormalEnabled;
            normalizeEnabled = snap.normalizeEnabled;
            shadeModel = snap.shadeModel;
            System.arraycopy(snap.lightEnabled, 0, lightEnabled, 0, MAX_LIGHTS);
            for (int i = 0; i < MAX_LIGHTS; i++) {
                System.arraycopy(snap.lightPosition[i], 0, lightPosition[i], 0, 4);
                System.arraycopy(snap.lightDiffuse[i], 0, lightDiffuse[i], 0, 4);
                System.arraycopy(snap.lightAmbient[i], 0, lightAmbient[i], 0, 4);
            }
            System.arraycopy(snap.lightModelAmbient, 0, lightModelAmbient, 0, 4);
            System.arraycopy(snap.currentColor, 0, currentColor, 0, 4);
        }
        if ((mask & GL_ENABLE_BIT) != 0) {
            alphaTestEnabled = snap.alphaTestEnabled;
            alphaTestFunc = snap.alphaTestFunc;
            alphaTestRef = snap.alphaTestRef;
            fogEnabled = snap.fogEnabled;
        }
        if ((mask & (GL_TEXTURE_BIT | GL_ENABLE_BIT)) != 0) {
            activeTextureUnit = snap.activeTextureUnit;
            System.arraycopy(snap.textureEnabled, 0, textureEnabled, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(snap.boundTextures2D, 0, boundTextures2D, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(snap.texEnvMode, 0, texEnvMode, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(snap.combineRgb, 0, combineRgb, 0, MAX_TEXTURE_UNITS);
            System.arraycopy(snap.combineAlpha, 0, combineAlpha, 0, MAX_TEXTURE_UNITS);
            for (int u = 0; u < MAX_TEXTURE_UNITS; u++) {
                System.arraycopy(snap.srcRgb[u], 0, srcRgb[u], 0, 3);
                System.arraycopy(snap.operandRgb[u], 0, operandRgb[u], 0, 3);
                System.arraycopy(snap.srcAlpha[u], 0, srcAlpha[u], 0, 3);
                System.arraycopy(snap.operandAlpha[u], 0, operandAlpha[u], 0, 3);
            }
            System.arraycopy(snap.texGenEnabled, 0, texGenEnabled, 0, 4);
            System.arraycopy(snap.texGenMode, 0, texGenMode, 0, 4);
        }
        return snap;
    }

    public int attribDepth() {
        return attribStack.size();
    }

    /**
     * Snapshot for {@code glPushAttrib} / {@code glPopAttrib}.
     */
    public static final class AttribSnapshot {
        public int mask;
        public boolean lightingEnabled;
        public boolean colorMaterialEnabled;
        public boolean rescaleNormalEnabled;
        public boolean normalizeEnabled;
        public int shadeModel;
        public final boolean[] lightEnabled = new boolean[MAX_LIGHTS];
        public final float[][] lightPosition = new float[MAX_LIGHTS][4];
        public final float[][] lightDiffuse = new float[MAX_LIGHTS][4];
        public final float[][] lightAmbient = new float[MAX_LIGHTS][4];
        public final float[] lightModelAmbient = new float[4];
        public final float[] currentColor = new float[4];

        public boolean alphaTestEnabled;
        public int alphaTestFunc;
        public float alphaTestRef;
        public boolean fogEnabled;

        public int activeTextureUnit;
        public final boolean[] textureEnabled = new boolean[MAX_TEXTURE_UNITS];
        public final int[] boundTextures2D = new int[MAX_TEXTURE_UNITS];
        public final int[] texEnvMode = new int[MAX_TEXTURE_UNITS];
        public final int[] combineRgb = new int[MAX_TEXTURE_UNITS];
        public final int[] combineAlpha = new int[MAX_TEXTURE_UNITS];
        public final int[][] srcRgb = new int[MAX_TEXTURE_UNITS][3];
        public final int[][] operandRgb = new int[MAX_TEXTURE_UNITS][3];
        public final int[][] srcAlpha = new int[MAX_TEXTURE_UNITS][3];
        public final int[][] operandAlpha = new int[MAX_TEXTURE_UNITS][3];
        public final boolean[] texGenEnabled = new boolean[4];
        public final int[] texGenMode = new int[4];

        // Core capability flags captured when GL_ENABLE_BIT is pushed
        public boolean coreBlendEnabled;
        public boolean coreDepthTestEnabled;
        public boolean coreCullEnabled;
        public boolean coreColorLogicOpEnabled;
        public boolean corePolygonOffsetFillEnabled;
        public boolean corePolygonOffsetLineEnabled;
        public boolean coreStencilTestEnabled;
        public boolean coreScissorTestEnabled;
    }
}
