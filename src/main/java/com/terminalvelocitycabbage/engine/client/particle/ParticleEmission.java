package com.terminalvelocitycabbage.engine.client.particle;

import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.List;

/**
 * Where and how one use of an effect happens. Set it up before handing it to {@link ParticleManager#burst} or
 * {@link ParticleManager#start}, and leave it alone after.
 */
public final class ParticleEmission {

    final ParticleEffect effect;
    final Vector3d position;
    final Vector3f direction = new Vector3f(0, 1, 0), scale = new Vector3f(1), velocity = new Vector3f();
    List<ParticleSprite> sprites;
    int count = -1; // the effect's own burst

    public ParticleEmission(ParticleEffect effect, Vector3dc position) {
        this.effect = effect;
        this.position = new Vector3d(position);
        this.sprites = effect.sprites;
    }

    /**
     * Turns the effect's shape, which faces up, to face this way
     */
    public ParticleEmission direction(Vector3fc direction) {
        direction.normalize(this.direction);
        return this;
    }

    /**
     * Stretches the effect's shape, before it is turned
     */
    public ParticleEmission scale(float x, float y, float z) {
        scale.set(x, y, z);
        return this;
    }

    /**
     * Starting velocity on top of the effect's, such as that of whatever emits it
     */
    public ParticleEmission velocity(Vector3fc velocity) {
        this.velocity.set(velocity);
        return this;
    }

    /**
     * Sprites to use instead of the effect's, from the same texture array
     */
    public ParticleEmission sprites(List<ParticleSprite> sprites) {
        this.sprites = List.copyOf(sprites);
        return this;
    }

    /**
     * How many particles a burst has, instead of the effect's own number
     */
    public ParticleEmission count(int count) {
        this.count = count;
        return this;
    }
}
