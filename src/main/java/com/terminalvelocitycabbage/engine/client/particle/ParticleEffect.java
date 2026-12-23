package com.terminalvelocitycabbage.engine.client.particle;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.Color;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * How one kind of particle looks and moves: built once, registered through ParticleEffectRegistrationEvent, then emitted as
 * often as needed with a {@link ParticleEmission}.
 */
public final class ParticleEffect {

    /**
     * How particles cover what is behind them.
     */
    public enum Blend {
        /** Each texel is solid or missing. The cheapest, and it hides what is behind it from later passes */
        CUTOUT,
        /** See-through by the color's alpha, such as smoke. Sorted from back to front every frame */
        ALPHA,
        /** Adds its color to what is behind it, such as sparks and fire */
        ADDITIVE
    }

    // Each particle picks its own value from one of these
    record Range(float min, float max) {

        float pick(float random) {
            return min + (max - min) * random;
        }
    }

    final Identifier textureArray;
    final List<ParticleSprite> sprites;
    final SpawnShape shape;
    final int minBurst, maxBurst;
    final float rate;
    final Range lifetime, speed, startSize, spin;
    final Vector3fc velocity, spread;
    final boolean turned;
    final Curve size;
    final ColorCurve color;
    final float framesPerSecond;
    final List<ParticleInfluence> influences;
    final ParticleMotion motion;
    final boolean collides;
    final float bounce, friction;
    final int piece, textureSize;
    final Blend blend;

    private ParticleEffect(Builder builder) {
        textureArray = builder.textureArray;
        sprites = List.copyOf(builder.sprites);
        shape = builder.shape;
        minBurst = builder.minBurst;
        maxBurst = builder.maxBurst;
        rate = builder.rate;
        lifetime = builder.lifetime;
        speed = builder.speed;
        startSize = builder.startSize;
        spin = builder.spin;
        velocity = builder.velocity;
        spread = builder.spread;
        turned = builder.turned;
        size = builder.size;
        color = builder.color;
        framesPerSecond = builder.framesPerSecond;
        influences = List.copyOf(builder.influences);
        motion = builder.motion;
        collides = builder.collides;
        bounce = builder.bounce;
        friction = builder.friction;
        piece = builder.piece;
        textureSize = builder.textureSize;
        blend = builder.blend;
    }

    /**
     * @param textureArray The texture array its textures are layers of, which the scene must load
     */
    public static Builder builder(Identifier textureArray) {
        return new Builder(textureArray);
    }

    public Identifier getTextureArray() {
        return textureArray;
    }

    public Blend getBlend() {
        return blend;
    }

    /**
     * @return How much of its texture each particle shows, 1 for all of it
     */
    public float getPieceSize() {
        return piece == 0 ? 1 : (float) piece / textureSize;
    }

    /**
     * Everything has a default but the texture array: a burst of 16 still particles a tenth of a unit across, from one point,
     * that last a second.
     */
    public static final class Builder {

        private final Identifier textureArray;
        private final List<ParticleSprite> sprites = new ArrayList<>();
        private final List<ParticleInfluence> influences = new ArrayList<>();
        private SpawnShape shape = SpawnShape.point();
        private int minBurst = 16, maxBurst = 16;
        private float rate = 20;
        private Range lifetime = new Range(1, 1), speed = new Range(0, 0), startSize = new Range(0.1f, 0.1f), spin = new Range(0, 0);
        private Vector3fc velocity = new Vector3f(), spread = new Vector3f();
        private boolean turned;
        private Curve size = Curve.constant(1);
        private ColorCurve color = ColorCurve.gradient(new Color(1f, 1f, 1f, 1f));
        private float framesPerSecond;
        private ParticleMotion motion;
        private boolean collides;
        private float bounce, friction;
        private int piece, textureSize;
        private Blend blend = Blend.CUTOUT;

        private Builder(Identifier textureArray) {
            this.textureArray = textureArray;
        }

        /**
         * Adds still textures, of which each particle picks one at random
         */
        public Builder textures(Identifier... textures) {
            for (var texture : textures) sprites.add(new ParticleSprite(texture));
            return this;
        }

        /**
         * Adds sprites, of which each particle picks one at random. An effect without any takes them from its emissions
         */
        public Builder sprites(ParticleSprite... sprites) {
            this.sprites.addAll(Arrays.asList(sprites));
            return this;
        }

        /**
         * Shows a random square piece of the texture on each particle instead of all of it
         * @param texels The piece's size
         * @param textureSize The size of the array's textures, so pieces line up with their texels
         */
        public Builder texturePiece(int texels, int textureSize) {
            if (texels < 1 || texels > textureSize) throw new IllegalArgumentException("A piece of " + texels + " texels doesn't fit a texture of " + textureSize);
            this.piece = texels;
            this.textureSize = textureSize;
            return this;
        }

        /**
         * How fast sprites of several frames play, looping. By default they play once over the particle's life
         */
        public Builder framesPerSecond(float framesPerSecond) {
            this.framesPerSecond = framesPerSecond;
            return this;
        }

        public Builder blend(Blend blend) {
            this.blend = blend;
            return this;
        }

        public Builder shape(SpawnShape shape) {
            this.shape = shape;
            return this;
        }

        /**
         * How many particles a burst has
         */
        public Builder burst(int min, int max) {
            this.minBurst = min;
            this.maxBurst = max;
            return this;
        }

        /**
         * How many particles per second a {@link ParticleEmitter} emits
         */
        public Builder rate(float perSecond) {
            this.rate = perSecond;
            return this;
        }

        /**
         * In seconds
         */
        public Builder lifetime(float min, float max) {
            if (min <= 0 || max < min) throw new IllegalArgumentException("A particle's lifetime must be more than 0, not " + min + " to " + max);
            this.lifetime = new Range(min, max);
            return this;
        }

        /**
         * How fast particles start out, in units per second, the way the shape heads them
         */
        public Builder speed(float min, float max) {
            this.speed = new Range(min, max);
            return this;
        }

        /**
         * Starting velocity on top of the speed, the same way whichever way the emission faces
         * @param spread The most each axis may differ from it at random, either way
         */
        public Builder velocity(Vector3fc velocity, Vector3fc spread) {
            this.velocity = new Vector3f(velocity);
            this.spread = new Vector3f(spread);
            return this;
        }

        /**
         * How many units across particles are, before the size curve
         */
        public Builder size(float min, float max) {
            this.startSize = new Range(min, max);
            return this;
        }

        /**
         * Multiplies the size over the particle's life
         */
        public Builder sizeOverLife(Curve size) {
            this.size = size;
            return this;
        }

        public Builder colorOverLife(ColorCurve color) {
            this.color = color;
            return this;
        }

        /**
         * Starts each particle turned a random way instead of upright
         */
        public Builder randomRotation() {
            this.turned = true;
            return this;
        }

        /**
         * How fast particles turn, in radians per second
         */
        public Builder spin(float min, float max) {
            this.spin = new Range(min, max);
            return this;
        }

        /**
         * Adds influences, applied in order every frame
         */
        public Builder influences(ParticleInfluence... influences) {
            this.influences.addAll(Arrays.asList(influences));
            return this;
        }

        /**
         * Moves particles by a function of time
         */
        public Builder motion(ParticleMotion motion) {
            this.motion = motion;
            return this;
        }

        /**
         * Stops particles at whatever the game's {@link ParticleCollider} says is solid
         * @param bounce The share of its speed a particle keeps when it hits something, 0 to 1
         * @param friction How quickly particles on the ground slow down: the share of speed lost per second, roughly
         */
        public Builder collide(float bounce, float friction) {
            this.collides = true;
            this.bounce = bounce;
            this.friction = friction;
            return this;
        }

        public ParticleEffect build() {
            return new ParticleEffect(this);
        }
    }
}
