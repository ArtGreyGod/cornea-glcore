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
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL40;

/**
 * Owns the active OpenGL 4.1 Core emulation state and GPU resources on the render thread.
 */
public final class GlCoreContext {
    private static final Logger LOGGER = LogManager.getLogger("cornea-glcore");
    private static final boolean ERROR_CHECK = Boolean.getBoolean("cornea.glErrorCheck");

    private static GlCoreContext instance;

    private final GlCoreState state = new GlCoreState();
    private final QuadIndexBuffer quadIndexBuffer = new QuadIndexBuffer();
    private final CoreShaderManager shaderManager = new CoreShaderManager();
    private final CoreDrawEngine drawEngine = new CoreDrawEngine(state, quadIndexBuffer, shaderManager);
    private boolean initialized;
    private int glErrorCount;
    private int attribPopGeneration;
    private Runnable externalProgramDrawHook;
    private final IntSet tessellationPrograms = new IntOpenHashSet();

    private GlCoreContext() {
    }

    public static GlCoreContext get() {
        if (instance == null) {
            instance = new GlCoreContext();
        }
        return instance;
    }

    public GlCoreState state() {
        return state;
    }

    public CoreDrawEngine drawEngine() {
        return drawEngine;
    }

    public QuadIndexBuffer quadIndexBuffer() {
        return quadIndexBuffer;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public int getGlErrorCount() {
        return glErrorCount;
    }

    public int getAttribPopGeneration() {
        return attribPopGeneration;
    }

    /**
     * Registers a callback that runs right before every draw made with a non-emulated shader program, so its owner
     * can upload the fixed-function state (matrices, fog, ...) that Core GL no longer provides to shaders.
     */
    public void setExternalProgramDrawHook(Runnable hook) {
        this.externalProgramDrawHook = hook;
    }

    public void onExternalProgramDraw() {
        if (externalProgramDrawHook != null) {
            externalProgramDrawHook.run();
        }
    }

    /**
     * Programs with tessellation stages can only draw patches, so everything that would be triangles is drawn as
     * patches of three vertices instead.
     */
    public void setUsesTessellation(int program, boolean usesTessellation) {
        if (usesTessellation) {
            tessellationPrograms.add(program);
        } else {
            tessellationPrograms.remove(program);
        }
    }

    /**
     * @return the primitive type to draw triangles with, given the current program
     */
    public int trianglesMode() {
        return !tessellationPrograms.isEmpty() && tessellationPrograms.contains(state.externalProgram)
                ? GL40.GL_PATCHES : GL11.GL_TRIANGLES;
    }

    public void bumpAttribPopGeneration() {
        attribPopGeneration++;
    }

    /**
     * Initializes GPU objects (VAOs, EBO, Core 4.1 emulation shaders) right after
     * {@code GL.createCapabilities()} completes on the render thread.
     */
    public void initOnCurrentThread() {
        if (initialized) {
            return;
        }
        String vendor = GL11.glGetString(GL11.GL_VENDOR);
        String renderer = GL11.glGetString(GL11.GL_RENDERER);
        String version = GL11.glGetString(GL11.GL_VERSION);

        float[] lineRange = new float[2];
        GL11.glGetFloatv(GL12.GL_ALIASED_LINE_WIDTH_RANGE, lineRange);
        if (lineRange[1] >= lineRange[0] && lineRange[1] > 0.0f) {
            state.minLineWidth = lineRange[0];
            state.maxLineWidth = lineRange[1];
        }

        // Drain any pre-existing error from window/capabilities creation before initializing Cornea.
        while (GL11.glGetError() != GL11.GL_NO_ERROR) {
            // Drain
        }

        quadIndexBuffer.init();
        shaderManager.init();
        drawEngine.init();
        initialized = true;

        checkError("initOnCurrentThread");
        LOGGER.info(
                "Initialized Cornea Core GL: version='{}', vendor='{}', renderer='{}', lineWidth=[{}, {}], glErrorCheck={}",
                version, vendor, renderer, state.minLineWidth, state.maxLineWidth, ERROR_CHECK);
    }

    public float clampLineWidth(float width) {
        if (width < state.minLineWidth) {
            return state.minLineWidth;
        }
        if (width > state.maxLineWidth) {
            return state.maxLineWidth;
        }
        return width;
    }

    public void checkError(String stage) {
        if (!ERROR_CHECK || !initialized) {
            return;
        }
        int err;
        while ((err = GL11.glGetError()) != GL11.GL_NO_ERROR) {
            glErrorCount++;
            LOGGER.error("OpenGL error 0x{} ({}) at stage '{}'",
                    Integer.toHexString(err), err, stage, new Throwable("GL error stack"));
        }
    }
}
