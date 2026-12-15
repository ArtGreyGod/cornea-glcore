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

import dev.cornea.glcore.state.GlCoreState;
import dev.cornea.glcore.state.MatrixStack;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatrixStackTest {
    private static final float EPS = 1e-5f;

    @Test
    void identityAndPushPopIsolation() {
        MatrixStack stack = new MatrixStack(8);
        assertEquals(1, stack.depth());
        stack.translate(3.0f, 4.0f, 5.0f);
        stack.push();
        assertEquals(2, stack.depth());
        stack.scale(2.0f, 2.0f, 2.0f);
        stack.loadIdentity();
        float[] tmp = new float[16];
        stack.readCurrent(tmp);
        assertArrayEquals(new float[] {
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 1
        }, tmp, EPS);

        stack.pop();
        assertEquals(1, stack.depth());
        stack.readCurrent(tmp);
        assertEquals(3.0f, tmp[12], EPS);
        assertEquals(4.0f, tmp[13], EPS);
        assertEquals(5.0f, tmp[14], EPS);
    }

    @Test
    void translateRotateScaleAndOrthoTransform() {
        MatrixStack stack = new MatrixStack(8);
        stack.translate(10.0f, 0.0f, 0.0f);
        stack.rotate(90.0f, 0.0f, 0.0f, 1.0f);
        stack.scale(2.0f, 3.0f, 1.0f);

        float[] out = new float[4];
        // Local (1, 0, 0, 1) -> scaled (2,0,0) -> rotated 90deg Z -> (0,2,0) -> translated -> (10,2,0)
        stack.transformVector4(1.0f, 0.0f, 0.0f, 1.0f, out);
        assertArrayEquals(new float[] { 10.0f, 2.0f, 0.0f, 1.0f }, out, EPS);

        MatrixStack proj = new MatrixStack(8);
        proj.ortho(0.0, 1280.0, 720.0, 0.0, 1000.0, 3000.0);
        proj.transformVector4(640.0f, 360.0f, -2000.0f, 1.0f, out);
        assertArrayEquals(new float[] { 0.0f, 0.0f, 0.0f, 1.0f }, out, EPS);
    }

    @Test
    void bufferStoreAndMultDoNotMutateBufferPosition() {
        MatrixStack a = new MatrixStack(8);
        a.translate(1.0f, 2.0f, 3.0f);
        FloatBuffer buf = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buf.position(0);
        a.store(buf);
        assertEquals(0, buf.position());
        assertEquals(16, buf.limit());

        MatrixStack b = new MatrixStack(8);
        b.scale(2.0f, 4.0f, 8.0f);
        b.multMatrix(buf);
        assertEquals(0, buf.position());

        float[] p = new float[4];
        b.transformVector4(0.0f, 0.0f, 0.0f, 1.0f, p);
        assertArrayEquals(new float[] { 2.0f, 8.0f, 24.0f, 1.0f }, p, EPS);
    }

    @Test
    void normalMatrixInverseTransposeHandlesNonUniformScale() {
        MatrixStack mv = new MatrixStack(8);
        mv.rotate(90.0f, 0.0f, 0.0f, 1.0f);
        mv.scale(2.0f, 4.0f, 1.0f);

        float[] normalMat = new float[9];
        mv.computeNormalMatrix(normalMat);
        // Column-major 3x3: col 0 = (0, 0.5, 0), col 1 = (-0.25, 0, 0), col 2 = (0, 0, 1)
        assertEquals(0.0f, normalMat[0], EPS);
        assertEquals(0.5f, normalMat[1], EPS);
        assertEquals(-0.25f, normalMat[3], EPS);
        assertEquals(0.0f, normalMat[4], EPS);
        assertEquals(1.0f, normalMat[8], EPS);
    }

    @Test
    void stackOverflowAndUnderflowThrow() {
        MatrixStack stack = new MatrixStack(2);
        assertThrows(IllegalStateException.class, stack::pop);
        stack.push();
        assertThrows(IllegalStateException.class, stack::push);
    }

    @Test
    void lightPositionTransformsIntoEyeSpaceAndAttribPushPopRestores() {
        GlCoreState state = new GlCoreState();
        state.modelView.rotate(90.0f, 0.0f, 1.0f, 0.0f);
        FloatBuffer pos = FloatBuffer.wrap(new float[] { 0.0f, 0.0f, 1.0f, 0.0f });
        state.setLight(GlCoreState.GL_LIGHT0, GlCoreState.GL_POSITION, pos);
        // Rotating +Z by +90 deg around Y produces +X in eye space.
        assertEquals(1.0f, state.lightPosition[0][0], EPS);
        assertEquals(0.0f, state.lightPosition[0][1], EPS);
        assertEquals(0.0f, state.lightPosition[0][2], EPS);

        state.activeTextureUnit = 1;
        state.boundTextures2D[1] = 42;
        state.textureEnabled[1] = true;
        state.pushAttributes(GlCoreState.GL_TEXTURE_BIT | GlCoreState.GL_ENABLE_BIT, null);

        state.activeTextureUnit = 0;
        state.boundTextures2D[1] = 99;
        state.textureEnabled[1] = false;
        assertEquals(1, state.attribDepth());

        state.popAttributes();
        assertEquals(0, state.attribDepth());
        assertEquals(1, state.activeTextureUnit);
        assertEquals(42, state.boundTextures2D[1]);
        assertTrue(state.textureEnabled[1]);
    }

    @Test
    void loadMatrixReplacesOnlyTheTopEntryAndCopiesItsInput() {
        MatrixStack stack = new MatrixStack(4);
        stack.translate(1.0f, 2.0f, 3.0f);
        float[] below = stack.copyCurrent();
        stack.push();

        float[] loaded = new float[16];
        for (int i = 0; i < 16; i++) {
            loaded[i] = i;
        }
        stack.loadMatrix(loaded);
        loaded[0] = 99.0f;

        assertEquals(0.0f, stack.copyCurrent()[0]);
        assertEquals(15.0f, stack.copyCurrent()[15]);
        stack.pop();
        assertArrayEquals(below, stack.copyCurrent());
    }
}
