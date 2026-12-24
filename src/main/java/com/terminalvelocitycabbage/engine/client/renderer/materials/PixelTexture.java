package com.terminalvelocitycabbage.engine.client.renderer.materials;

import java.nio.ByteBuffer;

/**
 * A texture made from pixels at runtime rather than from a resource, see {@link TextureCache#setTexture}
 */
public class PixelTexture extends Texture {

    /**
     * @param pixels A direct buffer of width * height RGBA pixels, 4 bytes each, top row first. It is read before this returns
     */
    public PixelTexture(int width, int height, ByteBuffer pixels) {
        if (pixels.remaining() != width * height * 4) throw new IllegalArgumentException("Expected " + width * height * 4 + " bytes for a " + width + "x" + height + " texture, got " + pixels.remaining());
        generateOpenGLTexture(width, height, 4, pixels);
    }
}
