package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.client.sound.SoundSource;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.ecs.Component;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector3f;

//TODO add utilities for playing with different pitches etc, not required in MVP
public class SoundSourceComponent implements Component {

    transient SoundSource source; //made when first used and given back when freed, as devices only have so many

    private SoundSource source() {
        if (source == null) ClientBase.getInstance().getSoundManager().addSoundSource(source = new SoundSource());
        return source;
    }

    @Override
    public void setDefaults() {
        source = null;
    }

    @Override
    public void cleanup() {
        if (source != null) ClientBase.getInstance().getSoundManager().removeSoundSource(source);
    }

    public void update(TransformationComponent transformation, VelocityComponent velocity) {
        source().setPosition(transformation.getPosition());
        source.setVelocity(velocity.getVelocity());
        source.setDirection(transformation.getRotation().getEulerAnglesXYZ(new Vector3f()));
    }

    public void playSound(Identifier sound) {
        source().setSound(sound);
        source.setLooping(false);
        source.play();
    }

    public void loopSound(Identifier sound) {
        source().setSound(sound);
        source.setLooping(true);
        source.play();
    }

    public void pause() {
        if (source != null) source.pause();
    }

    public void stop() {
        if (source != null) source.stop();
    }

    public boolean isPlaying() {
        return source != null && source.isPlaying();
    }
}
