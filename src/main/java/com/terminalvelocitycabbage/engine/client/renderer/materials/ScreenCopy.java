package com.terminalvelocitycabbage.engine.client.renderer.materials;

import com.terminalvelocitycabbage.engine.debug.Log;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;
import static org.lwjgl.opengl.GL30.*;

/**
 * Single-sample copies of the window's color and depth, for shaders that sample what has been drawn so far, such as
 * refraction, fog by the depth behind a surface, or screen-space reflections. {@link #copy} blits the default framebuffer
 * into them, resolving multisampling. Must be created and used on the thread owning the GL context.
 */
public class ScreenCopy {

    private final int framebuffer;
    private final int colorTexture;
    private final int depthTexture;
    private int width;
    private int height;

    public ScreenCopy() {
        framebuffer = glGenFramebuffers();
        colorTexture = glGenTextures();
        depthTexture = glGenTextures();
    }

    /**
     * Copies the default framebuffer's current color and depth, resizing the copies first if the window size changed.
     * Leaves the default framebuffer bound. Does nothing at a zero size, such as while the window is minimized
     * @param width The window's framebuffer width in pixels
     * @param height The window's framebuffer height in pixels
     */
    public void copy(int width, int height) {
        //A minimized window reports a 0x0 framebuffer, which can't back the copy textures; keep the last copy instead
        if (width <= 0 || height <= 0) return;
        if (width != this.width || height != this.height) allocate(width, height);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
        //A same-size blit from a multisampled window resolves it: colors average, depth takes one sample. Depth requires
        //GL_NEAREST, and a resolve requires matching formats, so the copies use the usual default framebuffer formats
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT, GL_NEAREST);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    //(Re)creates both textures at the given size and attaches them to the copy framebuffer
    private void allocate(int width, int height) {
        this.width = width;
        this.height = height;
        glBindTexture(GL_TEXTURE_2D, colorTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        setParameters(GL_LINEAR);
        //Depth with stencil, so the format matches the usual default framebuffer (blits need matching depth formats)
        glBindTexture(GL_TEXTURE_2D, depthTexture);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH24_STENCIL8, width, height, 0, GL_DEPTH_STENCIL, GL_UNSIGNED_INT_24_8, (ByteBuffer) null);
        setParameters(GL_NEAREST);
        glBindTexture(GL_TEXTURE_2D, 0);
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, colorTexture, 0);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_TEXTURE_2D, depthTexture, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) Log.crash("Screen copy framebuffer is incomplete");
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    //Clamped, so samples just off screen (refraction, reflections) repeat the edge instead of wrapping to the other side
    private static void setParameters(int filter) {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    /**
     * Binds the color copy to a texture unit, for a sampler2D uniform set to that unit. Leaves unit 0 active
     * @param unit The texture unit, from 0
     */
    public void bindColor(int unit) {
        bind(unit, colorTexture);
    }

    /**
     * Binds the depth copy (window depth values, 0 to 1) to a texture unit, for a sampler2D uniform set to that unit.
     * Leaves unit 0 active
     * @param unit The texture unit, from 0
     */
    public void bindDepth(int unit) {
        bind(unit, depthTexture);
    }

    private static void bind(int unit, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glActiveTexture(GL_TEXTURE0);
    }

    /**
     * Deletes the copies and their framebuffer from the GPU
     */
    public void cleanup() {
        glDeleteFramebuffers(framebuffer);
        glDeleteTextures(colorTexture);
        glDeleteTextures(depthTexture);
    }
}
