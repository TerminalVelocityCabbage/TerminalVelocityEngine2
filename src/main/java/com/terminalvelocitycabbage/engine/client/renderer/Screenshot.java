package com.terminalvelocitycabbage.engine.client.renderer;

import com.terminalvelocitycabbage.engine.debug.Log;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30.glBindFramebuffer;

/**
 * Saves what the window shows as a PNG file.
 */
public final class Screenshot {

    private Screenshot() {
    }

    /**
     * Reads what has been drawn to the window this frame, then writes it to file on another thread, so the frame doesn't wait
     * for the encoding. Call on the thread owning the GL context, after drawing and before the buffers swap, such as from the
     * last node of a render graph. Missing folders are made. Does nothing at a zero size, such as while the window is minimized
     * @param file Where the PNG goes
     * @param width The window's framebuffer width in pixels
     * @param height The window's framebuffer height in pixels
     */
    public static void save(Path file, int width, int height) {
        if (width <= 0 || height <= 0) return;
        ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);
        // the default framebuffer's back buffer, which this frame was drawn to; a multisampled one reads resolved
        glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
        glReadBuffer(GL_BACK);
        glPixelStorei(GL_PACK_ALIGNMENT, 1);
        glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        Thread.ofVirtual().name("Screenshot writer").start(() -> write(file, pixels, width, height));
    }

    // Encodes the pixels, bottom row first as GL reads them, as an opaque image top row first
    private static void write(Path file, ByteBuffer pixels, int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = ((height - 1 - y) * width + x) * 4;
                image.setRGB(x, y, (pixels.get(i) & 0xFF) << 16 | (pixels.get(i + 1) & 0xFF) << 8 | pixels.get(i + 2) & 0xFF);
            }
        }
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            ImageIO.write(image, "png", file.toFile());
            Log.info("Saved screenshot " + file.toAbsolutePath());
        } catch (IOException e) {
            Log.error("Can't save screenshot " + file + ": " + e);
        }
    }
}
