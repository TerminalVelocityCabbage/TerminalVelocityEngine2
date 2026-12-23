package com.terminalvelocitycabbage.engine.client.particle;

import org.joml.Vector3f;

import java.util.random.RandomGenerator;

/**
 * Where an effect's particles start, and which way each one heads. Shapes face up (+y); an emission turns them to its direction
 * and can scale them.
 */
@FunctionalInterface
public interface SpawnShape {

    /**
     * @param position Where to write a starting point, relative to the emission
     * @param outward Where to write the unit direction the particle heads in, which the effect's speed multiplies
     */
    void sample(RandomGenerator random, Vector3f position, Vector3f outward);

    /**
     * One point, heading every way
     */
    static SpawnShape point() {
        return (random, position, outward) -> {
            position.zero();
            direction(random, outward);
        };
    }

    /**
     * Anywhere in a box, heading away from its center
     */
    static SpawnShape box(float width, float height, float depth) {
        return (random, position, outward) -> {
            position.set((random.nextFloat() - 0.5f) * width, (random.nextFloat() - 0.5f) * height, (random.nextFloat() - 0.5f) * depth);
            away(random, position, outward);
        };
    }

    static SpawnShape cube(float size) {
        return box(size, size, size);
    }

    /**
     * Anywhere in a ball, heading away from its center
     */
    static SpawnShape sphere(float radius) {
        return (random, position, outward) -> {
            direction(random, outward);
            outward.mul(radius * (float) Math.cbrt(random.nextFloat()), position); // cube root, to fill the ball evenly
        };
    }

    /**
     * On the surface of a ball, heading away from its center
     */
    static SpawnShape sphereSurface(float radius) {
        return (random, position, outward) -> {
            direction(random, outward);
            outward.mul(radius, position);
        };
    }

    /**
     * Anywhere on a flat disc, heading straight up
     */
    static SpawnShape disc(float radius) {
        return (random, position, outward) -> {
            float angle = random.nextFloat() * 2 * (float) Math.PI, distance = radius * (float) Math.sqrt(random.nextFloat());
            position.set((float) Math.cos(angle) * distance, 0, (float) Math.sin(angle) * distance);
            outward.set(0, 1, 0);
        };
    }

    /**
     * On a flat circle, heading away from its center
     */
    static SpawnShape ring(float radius) {
        return (random, position, outward) -> {
            float angle = random.nextFloat() * 2 * (float) Math.PI;
            outward.set((float) Math.cos(angle), 0, (float) Math.sin(angle));
            outward.mul(radius, position);
        };
    }

    /**
     * One point, heading up within an angle (in radians) of straight up
     */
    static SpawnShape cone(float angle) {
        return (random, position, outward) -> {
            position.zero();
            // even over the cap of directions the cone covers
            float y = 1 - random.nextFloat() * (1 - (float) Math.cos(angle)), side = (float) Math.sqrt(Math.max(0, 1 - y * y));
            float around = random.nextFloat() * 2 * (float) Math.PI;
            outward.set((float) Math.cos(around) * side, y, (float) Math.sin(around) * side);
        };
    }

    // A random unit direction, every one as likely
    private static void direction(RandomGenerator random, Vector3f dest) {
        float y = random.nextFloat() * 2 - 1, side = (float) Math.sqrt(Math.max(0, 1 - y * y)), angle = random.nextFloat() * 2 * (float) Math.PI;
        dest.set((float) Math.cos(angle) * side, y, (float) Math.sin(angle) * side);
    }

    private static void away(RandomGenerator random, Vector3f position, Vector3f outward) {
        if (position.lengthSquared() < 1e-8f) direction(random, outward);
        else position.normalize(outward);
    }
}
