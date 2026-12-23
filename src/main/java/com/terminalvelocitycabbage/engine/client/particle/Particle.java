package com.terminalvelocitycabbage.engine.client.particle;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * One live particle. Its fields are public for influences and motions to read and write, as they run for every particle
 * every frame.
 */
public final class Particle {

    public final ParticleEffect effect;
    public final Vector3d position = new Vector3d(); // simulated, in world space
    public final Vector3d origin = new Vector3d(); // where its emission was
    public final Vector3f velocity = new Vector3f(); // units per second
    public final Vector3f offset = new Vector3f(); // from the effect's motion, added to position when drawn
    public final Vector4f color = new Vector4f(1); // now, without the sprite's tint
    public float age, lifetime; // seconds
    public float seed; // 0 to 1, fixed for life
    public float rotation, spin; // radians, and radians per second, about the line to the camera
    public float size; // now, in units across
    public boolean onGround; // whether it was stopped falling this frame

    ParticleSprite sprite;
    float baseSize; // before the effect's size curve
    float radius = Float.MAX_VALUE; // for collision
    float u, v; // where its piece of the texture starts

    Particle(ParticleEffect effect) {
        this.effect = effect;
    }

    /**
     * @return How much of its life it has lived, 0 to 1
     */
    public float life() {
        return Math.min(age / lifetime, 1);
    }

    public ParticleSprite getSprite() {
        return sprite;
    }

    /**
     * @return The texture it shows now: its sprite's frame for its age
     */
    public Identifier getTexture() {
        var frames = sprite.frames();
        if (effect.framesPerSecond > 0) return frames.get((int) (age * effect.framesPerSecond) % frames.size());
        return frames.get(Math.min((int) (life() * frames.size()), frames.size() - 1));
    }

    /**
     * @return Where its piece of the texture starts across it, 0 to 1
     */
    public float getU() {
        return u;
    }

    /**
     * @return Where its piece of the texture starts down it, 0 to 1
     */
    public float getV() {
        return v;
    }

    // Brings what is a function of its age up to date
    void evaluate() {
        float life = life();
        size = baseSize * effect.size.at(life);
        effect.color.at(life, color);
        if (effect.motion != null) effect.motion.offset(this, offset);
        // never grows, or a growing particle would reach into the surface it lies on and fall through
        radius = Math.min(radius, size / 2);
    }
}
