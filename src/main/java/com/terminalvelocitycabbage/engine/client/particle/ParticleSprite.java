package com.terminalvelocitycabbage.engine.client.particle;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.List;

/**
 * What a particle is textured with.
 * @param frames Textures of the effect's texture array, played in order (see {@link ParticleEffect.Builder#framesPerSecond}), or
 *               just one for a still particle
 * @param tint Multiplies the texture's color
 */
public record ParticleSprite(List<Identifier> frames, Vector3fc tint) {

    public ParticleSprite {
        if (frames.isEmpty()) throw new IllegalArgumentException("A particle sprite needs at least one texture");
        frames = List.copyOf(frames);
    }

    public ParticleSprite(Identifier... frames) {
        this(List.of(frames), new Vector3f(1));
    }
}
