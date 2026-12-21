package com.terminalvelocitycabbage.engine.client.renderer.materials;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL31.*;

/**
 * A buffer texture: a flat array of vec4 floats that shaders read by index with texelFetch on a samplerBuffer.
 * Unlike a uniform block it isn't capped at a few kilobytes (GL guarantees at least 65536 entries, most drivers allow
 * many millions) and works on GL 3.1+, so it suits lookup tables that grow with content, such as atlas regions.
 */
public class TextureBuffer {

    private final int bufferId;
    private final int textureId;

    /**
     * @param data The initial contents, 4 floats per entry; its length fixes the buffer's size
     */
    public TextureBuffer(float[] data) {
        bufferId = glGenBuffers();
        glBindBuffer(GL_TEXTURE_BUFFER, bufferId);
        glBufferData(GL_TEXTURE_BUFFER, data, GL_DYNAMIC_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
        //The texture is a view of the buffer as RGBA32F texels, one per entry
        textureId = glGenTextures();
        glBindTexture(GL_TEXTURE_BUFFER, textureId);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32F, bufferId);
        glBindTexture(GL_TEXTURE_BUFFER, 0);
    }

    /**
     * Overwrites part of this buffer
     * @param offsetBytes Where in the buffer to start writing (16 bytes per entry)
     * @param data The floats to write
     */
    public void update(long offsetBytes, float[] data) {
        glBindBuffer(GL_TEXTURE_BUFFER, bufferId);
        glBufferSubData(GL_TEXTURE_BUFFER, offsetBytes, data);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
    }

    /**
     * Replaces this buffer's contents and size, e.g. per-instance data rewritten every frame. The old storage is orphaned, so the
     * GPU can keep reading it for draws still in flight while the new data uploads
     * @param data The floats from its position to its limit, 4 per entry
     */
    public void upload(FloatBuffer data) {
        glBindBuffer(GL_TEXTURE_BUFFER, bufferId);
        glBufferData(GL_TEXTURE_BUFFER, data, GL_STREAM_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
    }

    /**
     * Binds this buffer to a texture unit, for a samplerBuffer uniform set to that unit. Leaves unit 0 active
     * @param unit The texture unit, from 0
     */
    public void bind(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_BUFFER, textureId);
        glActiveTexture(GL_TEXTURE0);
    }

    /**
     * Deletes this buffer and its texture from the GPU
     */
    public void cleanup() {
        glDeleteTextures(textureId);
        glDeleteBuffers(bufferId);
    }
}
