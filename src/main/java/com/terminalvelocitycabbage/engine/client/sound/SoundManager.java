package com.terminalvelocitycabbage.engine.client.sound;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class SoundManager {

    private SoundListener listener;
    private final Registry<SoundData> sounds;
    private final Set<SoundSource> soundSources; //concurrent, as any thread may give an entity one or free it

    public SoundManager() {
        listener = null;
        sounds = new Registry<>();
        soundSources = ConcurrentHashMap.newKeySet();
    }

    public void addSound(SoundData sound) {
        this.sounds.register(new Identifier(sound.getIdentifier().namespace(), "sound", sound.getIdentifier().name()), sound);
    }

    public SoundData getSound(Identifier sound) {
        return sounds.get(sound);
    }

    public SoundListener getListener() {
        return this.listener;
    }

    public void setListener(SoundListener listener) {
        if (this.listener != null) Log.warn("Overwriting existing sound listener, this is not recommended!");
        this.listener = listener;
    }

    public void addSoundSource(SoundSource soundSource) {
        soundSources.add(soundSource);
    }

    /**
     * Stops and frees a sound source, which can't be used after. Devices only have so many (often 256), so each has to be freed once
     * nothing plays it anymore
     */
    public void removeSoundSource(SoundSource soundSource) {
        if (soundSources.remove(soundSource)) soundSource.destroy();
    }

    public void cleanup() {
        soundSources.forEach(this::removeSoundSource); //before the sounds, as one a source still has can't be freed
        sounds.getRegistryContents().values().forEach(SoundData::destroy);
    }

}