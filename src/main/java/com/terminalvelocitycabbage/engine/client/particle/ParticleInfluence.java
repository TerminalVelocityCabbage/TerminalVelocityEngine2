package com.terminalvelocitycabbage.engine.client.particle;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Something that changes how particles move, applied to each of an effect's particles every frame, in the order the effect
 * lists them. The built-in ones are plain data, so they could also be run on the GPU; any function works too.
 */
@FunctionalInterface
public interface ParticleInfluence {

    /**
     * @param seconds The time since the last frame
     */
    void apply(Particle particle, float seconds);

    /**
     * Constant acceleration, in units per second squared
     */
    record Gravity(Vector3fc acceleration) implements ParticleInfluence {

        /**
         * @param strength How fast particles fall; negative for them to rise
         */
        public Gravity(float strength) {
            this(new Vector3f(0, -strength, 0));
        }

        @Override
        public void apply(Particle particle, float seconds) {
            particle.velocity.fma(seconds, acceleration);
        }
    }

    /**
     * Pulls velocity toward that of the air around the particle: still air slows it, moving air carries it along
     * @param strength The share of the difference lost per second, roughly: 1 is light, 10 is thick
     */
    record Drag(Vector3fc air, float strength) implements ParticleInfluence {

        public Drag(float strength) {
            this(new Vector3f(), strength);
        }

        @Override
        public void apply(Particle particle, float seconds) {
            particle.velocity.lerp(air, 1 - (float) Math.exp(-strength * seconds));
        }
    }

    /**
     * Accelerates particles toward a point, or away from it if strength is negative
     * @param point Relative to where the particles were emitted
     */
    record Attractor(Vector3fc point, float strength) implements ParticleInfluence {

        @Override
        public void apply(Particle particle, float seconds) {
            float x = (float) (particle.origin.x + point.x() - particle.position.x);
            float y = (float) (particle.origin.y + point.y() - particle.position.y);
            float z = (float) (particle.origin.z + point.z() - particle.position.z);
            float distance = (float) Math.sqrt(x * x + y * y + z * z);
            if (distance > 1e-4f) particle.velocity.add(x * strength * seconds / distance, y * strength * seconds / distance, z * strength * seconds / distance);
        }
    }

    /**
     * Accelerates particles around a vertical axis through where they were emitted
     * @param spin Around it, counterclockwise from above
     * @param pull In toward it, which keeps them from flying off
     */
    record Vortex(float spin, float pull) implements ParticleInfluence {

        @Override
        public void apply(Particle particle, float seconds) {
            float x = (float) (particle.position.x - particle.origin.x), z = (float) (particle.position.z - particle.origin.z);
            float distance = (float) Math.sqrt(x * x + z * z);
            if (distance < 1e-4f) return;
            x *= seconds / distance;
            z *= seconds / distance;
            particle.velocity.add(z * spin - x * pull, 0, -x * spin - z * pull);
        }
    }

    /**
     * Pushes particles about with smooth swirls that change over time
     * @param strength The strongest push, in units per second squared
     * @param scale The size of the swirls
     */
    record Turbulence(float strength, float scale) implements ParticleInfluence {

        @Override
        public void apply(Particle particle, float seconds) {
            // sines of the other two axes, so the push never piles particles up; each particle's seed shifts them in time
            double x = particle.position.x / scale, y = particle.position.y / scale, z = particle.position.z / scale, time = particle.age + particle.seed;
            float push = strength * seconds / 2;
            particle.velocity.add((float) (Math.sin(y * 2.1 + time) + Math.cos(z * 1.7 - time)) * push,
                    (float) (Math.sin(z * 1.9 + time) + Math.cos(x * 2.3 - time)) * push,
                    (float) (Math.sin(x * 1.8 + time) + Math.cos(y * 2.2 - time)) * push);
        }
    }
}
