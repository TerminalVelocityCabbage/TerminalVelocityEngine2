package com.terminalvelocitycabbage.engine.client.renderer.materials;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.lwjgl.opengl.GL;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT;
import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.glTexSubImage3D;
import static org.lwjgl.opengl.GL12.glTexImage3D;
import static org.lwjgl.opengl.GL30.GL_TEXTURE_2D_ARRAY;
import static org.lwjgl.opengl.GL30.glGenerateMipmap;

/**
 * A GL_TEXTURE_2D_ARRAY with one same-sized texture per layer, sampled in shaders with a sampler2DArray and
 * vec3(u, v, layer). Unlike an {@link Atlas} each layer wraps by itself (GL_REPEAT), so uvs past 1 tile the texture,
 * and mipmaps never blend neighbouring textures together.
 */
public class TextureArray extends Texture {

    /**
     * @param mipmaps Whether to generate and sample mipmaps when minified, smoothing distant geometry
     * @param anisotropy The anisotropic filtering level (1 is off), clamped to what the driver supports; sharpens
     *                   surfaces seen at a grazing angle. Ignored when the driver doesn't support it
     */
    public record Config(boolean mipmaps, float anisotropy) {
        public static final Config DEFAULT = new Config(true, 16f);
    }

    private final Map<Identifier, Integer> layers = new HashMap<>();
    private final int layerCount;

    public TextureArray(Map<Identifier, Resource> textureResources, Config config) {
        if (textureResources.isEmpty()) Log.crash("Cannot create a texture array with no textures");
        layerCount = textureResources.size();

        int textureID = glGenTextures();
        if (textureID == 0) Log.crash("texture generation failed");
        glBindTexture(GL_TEXTURE_2D_ARRAY, textureID);

        //Every layer is decoded and uploaded in turn; the first one fixes the size the rest must match
        for (Map.Entry<Identifier, Resource> entry : textureResources.entrySet()) {
            var data = Data.fromResource(entry.getKey(), entry.getValue());
            if (layers.isEmpty()) {
                width = data.width();
                height = data.height();
                //Allocate every layer of the base level at once (null data), then fill them one by one
                glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA8, width, height, layerCount, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
            } else if (data.width() != width || data.height() != height) {
                Log.crash("Texture " + entry.getKey() + " is " + data.width() + "x" + data.height() + " but its texture array's textures are " + width + "x" + height);
            }
            fillTransparentTexels(data.imageBuffer());
            glTexSubImage3D(GL_TEXTURE_2D_ARRAY, 0, 0, 0, layers.size(), width, height, 1, GL_RGBA, GL_UNSIGNED_BYTE, data.imageBuffer());
            layers.put(entry.getKey(), layers.size());
            data.free();
        }

        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_REPEAT);
        //Nearest within a level keeps texels crisp up close; blending between levels hides the switch between them
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, config.mipmaps() ? GL_NEAREST_MIPMAP_LINEAR : GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        if (config.mipmaps()) glGenerateMipmap(GL_TEXTURE_2D_ARRAY);
        //Core in GL 4.6, otherwise the EXT/ARB extension; all three share these enum values
        var caps = GL.getCapabilities();
        if (config.anisotropy() > 1f && (caps.OpenGL46 || caps.GL_ARB_texture_filter_anisotropic || caps.GL_EXT_texture_filter_anisotropic)) {
            glTexParameterf(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAX_ANISOTROPY_EXT, Math.min(config.anisotropy(), glGetFloat(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT)));
        }
        glBindTexture(GL_TEXTURE_2D_ARRAY, 0);

        this.textureID = textureID;
    }

    /**
     * Gives every fully transparent texel the average colour of the visible ones, keeping its alpha at 0. Mipmapping and
     * anisotropic/linear sampling average transparent texels' rgb into cutout edges, and image editors usually store
     * black there, which darkens cutout textures (leaves) at a distance
     * @param pixels RGBA8 pixels, edited in place
     */
    private static void fillTransparentTexels(ByteBuffer pixels) {
        long r = 0, g = 0, b = 0, visible = 0;
        for (int i = 0; i < pixels.limit(); i += 4) {
            if (pixels.get(i + 3) == 0) continue;
            r += pixels.get(i) & 0xFF;
            g += pixels.get(i + 1) & 0xFF;
            b += pixels.get(i + 2) & 0xFF;
            visible++;
        }
        //Nothing to fill from in a fully transparent texture, nothing to fill in an opaque one
        if (visible == 0 || visible == pixels.limit() / 4) return;
        for (int i = 0; i < pixels.limit(); i += 4) {
            if (pixels.get(i + 3) != 0) continue;
            pixels.put(i, (byte) (r / visible)).put(i + 1, (byte) (g / visible)).put(i + 2, (byte) (b / visible));
        }
    }

    /**
     * @param textureIdentifier A texture in this array
     * @return Its layer, from 0 to {@link #getLayerCount()}, or null if it isn't in this array
     */
    public Integer getLayer(Identifier textureIdentifier) {
        return layers.get(textureIdentifier);
    }

    /**
     * @return How many textures (layers) this array holds
     */
    public int getLayerCount() {
        return layerCount;
    }

    /**
     * Binds this array to the active texture unit, for a sampler2DArray uniform set to that unit
     */
    @Override
    public void bind() {
        glBindTexture(GL_TEXTURE_2D_ARRAY, getTextureID());
    }
}
