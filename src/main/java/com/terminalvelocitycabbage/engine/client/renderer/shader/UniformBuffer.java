package com.terminalvelocitycabbage.engine.client.renderer.shader;

import static org.lwjgl.opengl.GL31.*;

/**
 * A uniform buffer object: a block of uniform data shared by every shader program bound to the same binding point,
 * updatable in place without re-sending the whole block.
 * Lay out data to the GLSL block's std140 rules (e.g. an array of vec4 is tightly packed floats, 16 bytes per element).
 */
public class UniformBuffer {

    private final int bufferId;
    private final int binding;

    /**
     * @param binding The binding point shader programs read this buffer from, see {@link ShaderProgram#bindUniformBlock}
     * @param sizeBytes The size of the buffer in bytes
     */
    public UniformBuffer(int binding, long sizeBytes) {
        this.binding = binding;
        bufferId = glGenBuffers();
        glBindBuffer(GL_UNIFORM_BUFFER, bufferId);
        glBufferData(GL_UNIFORM_BUFFER, sizeBytes, GL_DYNAMIC_DRAW);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
        bind();
    }

    /**
     * Binds this buffer to its binding point. Binding points are global GL state that other code (e.g. NanoVG) also binds
     * buffers to, so call this before drawing with programs that read it
     */
    public void bind() {
        glBindBufferBase(GL_UNIFORM_BUFFER, binding, bufferId);
    }

    /**
     * Overwrites part of this buffer
     * @param offsetBytes Where in the buffer to start writing
     * @param data The floats to write
     */
    public void update(long offsetBytes, float[] data) {
        glBindBuffer(GL_UNIFORM_BUFFER, bufferId);
        glBufferSubData(GL_UNIFORM_BUFFER, offsetBytes, data);
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    /**
     * @return The binding point this buffer is bound to
     */
    public int getBinding() {
        return binding;
    }

    /**
     * Deletes this buffer from the GPU
     */
    public void cleanup() {
        glDeleteBuffers(bufferId);
    }
}
