package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.client.renderer.materials.TextureArray;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.HashMap;
import java.util.Map;

public class ConfigureTexturesEvent extends Event {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "configure_textures");

    private final GameFileSystem fileSystem;

    private final Map<Identifier, Map<Identifier, Resource>> texturesToCompileToAtlas;
    private final Map<Identifier, Resource> singleTextures;
    private final Map<Identifier, Map<Identifier, Resource>> texturesToCompileToArray;
    private final Map<Identifier, TextureArray.Config> textureArrayConfigs;

    public ConfigureTexturesEvent(GameFileSystem fileSystem) {
        super(EVENT);
        this.fileSystem = fileSystem;
        texturesToCompileToAtlas = new HashMap<>();
        singleTextures = new HashMap<>();
        texturesToCompileToArray = new HashMap<>();
        textureArrayConfigs = new HashMap<>();
    }

    public Identifier registerAtlas(String namespace, String atlasName) {
        var atlasIdentifier = new Identifier(namespace, "atlas", atlasName);
        texturesToCompileToAtlas.putIfAbsent(atlasIdentifier, new HashMap<>());
        return atlasIdentifier;
    }

    /**
     * Registers a texture array, which textures are then added to like an atlas, with {@link #addTexture}
     * @param config Its mipmap and anisotropic filtering settings
     * @return The array's identifier, for {@link #addTexture} and a scene's texture arrays
     */
    public Identifier registerTextureArray(String namespace, String arrayName, TextureArray.Config config) {
        var arrayIdentifier = new Identifier(namespace, "texture_array", arrayName);
        texturesToCompileToArray.putIfAbsent(arrayIdentifier, new HashMap<>());
        textureArrayConfigs.putIfAbsent(arrayIdentifier, config);
        return arrayIdentifier;
    }

    /**
     * @param textureIdentifier The texture to add
     * @param atlasIdentifiers The atlases and/or texture arrays to add it to, or none to make it a single texture
     */
    public void addTexture(Identifier textureIdentifier, Identifier... atlasIdentifiers) {
        if (atlasIdentifiers.length == 0) {
            singleTextures.putIfAbsent(textureIdentifier, fileSystem.getResource(ResourceCategory.TEXTURE, textureIdentifier));
        } else {
            for (Identifier atlasIdentifier : atlasIdentifiers) {
                //Atlases and texture arrays share this method; their identifiers' types ("atlas", "texture_array") keep them apart
                var group = texturesToCompileToAtlas.containsKey(atlasIdentifier) ? texturesToCompileToAtlas.get(atlasIdentifier) : texturesToCompileToArray.get(atlasIdentifier);
                if (group == null) Log.crash("Tried to add a texture to a non-existent atlas or texture array: " + atlasIdentifier + " make sure that it is registered beforehand");
                group.putIfAbsent(textureIdentifier, fileSystem.getResource(ResourceCategory.TEXTURE, textureIdentifier));
            }
        }
    }

    public Map<Identifier, Map<Identifier, Resource>> getTexturesToCompileToAtlas() {
        return texturesToCompileToAtlas;
    }

    public Map<Identifier, Resource> getSingleTextures() {
        return singleTextures;
    }

    public Map<Identifier, Map<Identifier, Resource>> getTexturesToCompileToArray() {
        return texturesToCompileToArray;
    }

    public Map<Identifier, TextureArray.Config> getTextureArrayConfigs() {
        return textureArrayConfigs;
    }
}
