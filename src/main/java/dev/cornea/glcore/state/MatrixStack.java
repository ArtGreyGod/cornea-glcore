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
import java.util.Arrays;

/**
 * Software 4x4 column-major float matrix stack matching OpenGL fixed-function matrix semantics.
 */
public final class MatrixStack {
    private static final int MAT4_SIZE = 16;

    private final float[][] stack;
    private final int maxDepth;
    private int topIndex;

    public MatrixStack(int maxDepth) {
        if (maxDepth < 1) {
            throw new IllegalArgumentException("maxDepth must be >= 1");
        }
        this.maxDepth = maxDepth;
        this.stack = new float[maxDepth][MAT4_SIZE];
        this.topIndex = 0;
        setIdentity(this.stack[0]);
    }

    public int depth() {
        return topIndex + 1;
    }

    public int maxDepth() {
        return maxDepth;
    }

    public void loadIdentity() {
        setIdentity(stack[topIndex]);
    }

    public void loadMatrix(float[] columnMajor16) {
        System.arraycopy(columnMajor16, 0, stack[topIndex], 0, MAT4_SIZE);
    }

    public void push() {
        if (topIndex + 1 >= maxDepth) {
            throw new IllegalStateException("Matrix stack overflow (depth=" + maxDepth + ")");
        }
        System.arraycopy(stack[topIndex], 0, stack[topIndex + 1], 0, MAT4_SIZE);
        topIndex++;
    }

    public void pop() {
        if (topIndex <= 0) {
            throw new IllegalStateException("Matrix stack underflow");
        }
        topIndex--;
    }

    public void translate(float x, float y, float z) {
        float[] m = stack[topIndex];
        m[12] += m[0] * x + m[4] * y + m[8] * z;
        m[13] += m[1] * x + m[5] * y + m[9] * z;
        m[14] += m[2] * x + m[6] * y + m[10] * z;
        m[15] += m[3] * x + m[7] * y + m[11] * z;
    }

    public void translate(double x, double y, double z) {
        translate((float) x, (float) y, (float) z);
    }

    public void scale(float x, float y, float z) {
        float[] m = stack[topIndex];
        for (int r = 0; r < 4; r++) {
            m[r] *= x;
            m[4 + r] *= y;
            m[8 + r] *= z;
        }
    }

    public void scale(double x, double y, double z) {
        scale((float) x, (float) y, (float) z);
    }

    public void rotate(float angleDegrees, float x, float y, float z) {
        float lenSq = x * x + y * y + z * z;
        if (lenSq < 1e-12f) {
            return;
        }
        double invLen = 1.0 / Math.sqrt(lenSq);
        double ux = x * invLen;
        double uy = y * invLen;
        double uz = z * invLen;

        double rad = Math.toRadians(angleDegrees);
        double c = Math.cos(rad);
        double s = Math.sin(rad);
        double t = 1.0 - c;

        float[] rot = new float[MAT4_SIZE];
        rot[0] = (float) (t * ux * ux + c);
        rot[1] = (float) (t * ux * uy + uz * s);
        rot[2] = (float) (t * ux * uz - uy * s);
        rot[3] = 0.0f;

        rot[4] = (float) (t * ux * uy - uz * s);
        rot[5] = (float) (t * uy * uy + c);
        rot[6] = (float) (t * uy * uz + ux * s);
        rot[7] = 0.0f;

        rot[8] = (float) (t * ux * uz + uy * s);
        rot[9] = (float) (t * uy * uz - ux * s);
        rot[10] = (float) (t * uz * uz + c);
        rot[11] = 0.0f;

        rot[12] = 0.0f;
        rot[13] = 0.0f;
        rot[14] = 0.0f;
        rot[15] = 1.0f;

        multMatrixRaw(rot);
    }

    public void ortho(double left, double right, double bottom, double top, double nearVal, double farVal) {
        double dx = right - left;
        double dy = top - bottom;
        double dz = farVal - nearVal;
        if (dx == 0.0 || dy == 0.0 || dz == 0.0) {
            return;
        }
        float[] orthoMat = new float[MAT4_SIZE];
        orthoMat[0] = (float) (2.0 / dx);
        orthoMat[5] = (float) (2.0 / dy);
        orthoMat[10] = (float) (-2.0 / dz);
        orthoMat[12] = (float) (-(right + left) / dx);
        orthoMat[13] = (float) (-(top + bottom) / dy);
        orthoMat[14] = (float) (-(farVal + nearVal) / dz);
        orthoMat[15] = 1.0f;
        multMatrixRaw(orthoMat);
    }

    /**
     * Multiplies current top matrix on the right by 16 column-major floats read from
     * {@code buf.position()} without mutating {@code buf}'s position or limit.
     */
    public void multMatrix(FloatBuffer buf) {
        int base = buf.position();
        float[] rhs = new float[MAT4_SIZE];
        for (int i = 0; i < MAT4_SIZE; i++) {
            rhs[i] = buf.get(base + i);
        }
        multMatrixRaw(rhs);
    }

    public void multMatrixRaw(float[] rhsColMajor) {
        float[] lhs = stack[topIndex];
        float[] out = new float[MAT4_SIZE];
        for (int col = 0; col < 4; col++) {
            int colOff = col * 4;
            float r0 = rhsColMajor[colOff];
            float r1 = rhsColMajor[colOff + 1];
            float r2 = rhsColMajor[colOff + 2];
            float r3 = rhsColMajor[colOff + 3];
            for (int row = 0; row < 4; row++) {
                out[colOff + row] =
                        lhs[row] * r0
                        + lhs[4 + row] * r1
                        + lhs[8 + row] * r2
                        + lhs[12 + row] * r3;
            }
        }
        System.arraycopy(out, 0, lhs, 0, MAT4_SIZE);
    }

    /**
     * Writes the 16 column-major floats into {@code out} starting at {@code out.position()}
     * without advancing its position, matching OpenGL {@code glGetFloatv} semantics.
     */
    public void store(FloatBuffer out) {
        float[] m = stack[topIndex];
        int base = out.position();
        for (int i = 0; i < MAT4_SIZE; i++) {
            out.put(base + i, m[i]);
        }
    }

    public void readCurrent(float[] out16) {
        System.arraycopy(stack[topIndex], 0, out16, 0, MAT4_SIZE);
    }

    public float[] copyCurrent() {
        return Arrays.copyOf(stack[topIndex], MAT4_SIZE);
    }

    /**
     * Computes the inverse-transpose of the upper-left 3x3 submatrix into {@code out9ColMajor}.
     */
    public void computeNormalMatrix(float[] out9ColMajor) {
        float[] m = stack[topIndex];
        float a00 = m[0], a10 = m[1], a20 = m[2];
        float a01 = m[4], a11 = m[5], a21 = m[6];
        float a02 = m[8], a12 = m[9], a22 = m[10];

        // Cofactors of A; since normal matrix is (A^{-1})^T = cofactor(A) / det(A)
        // in column-major layout, cofactor C(row, col) goes to column `col`, row `row` directly!
        float c00 = a11 * a22 - a12 * a21;
        float c10 = -(a01 * a22 - a02 * a21);
        float c20 = a01 * a12 - a02 * a11;

        float c01 = -(a10 * a22 - a12 * a20);
        float c11 = a00 * a22 - a02 * a20;
        float c21 = -(a00 * a12 - a02 * a10);

        float c02 = a10 * a21 - a11 * a20;
        float c12 = -(a00 * a21 - a01 * a20);
        float c22 = a00 * a11 - a01 * a10;

        float det = a00 * c00 + a01 * c01 + a02 * c02;
        if (Math.abs(det) < 1e-12f) {
            out9ColMajor[0] = a00; out9ColMajor[1] = a10; out9ColMajor[2] = a20;
            out9ColMajor[3] = a01; out9ColMajor[4] = a11; out9ColMajor[5] = a21;
            out9ColMajor[6] = a02; out9ColMajor[7] = a12; out9ColMajor[8] = a22;
            return;
        }
        float invDet = 1.0f / det;
        out9ColMajor[0] = c00 * invDet;
        out9ColMajor[1] = c10 * invDet;
        out9ColMajor[2] = c20 * invDet;
        out9ColMajor[3] = c01 * invDet;
        out9ColMajor[4] = c11 * invDet;
        out9ColMajor[5] = c21 * invDet;
        out9ColMajor[6] = c02 * invDet;
        out9ColMajor[7] = c12 * invDet;
        out9ColMajor[8] = c22 * invDet;
    }

    public void transformVector4(float x, float y, float z, float w, float[] out4) {
        float[] m = stack[topIndex];
        out4[0] = m[0] * x + m[4] * y + m[8] * z + m[12] * w;
        out4[1] = m[1] * x + m[5] * y + m[9] * z + m[13] * w;
        out4[2] = m[2] * x + m[6] * y + m[10] * z + m[14] * w;
        out4[3] = m[3] * x + m[7] * y + m[11] * z + m[15] * w;
    }

    private static void setIdentity(float[] m) {
        Arrays.fill(m, 0.0f);
        m[0] = 1.0f;
        m[5] = 1.0f;
        m[10] = 1.0f;
        m[15] = 1.0f;
    }
}
