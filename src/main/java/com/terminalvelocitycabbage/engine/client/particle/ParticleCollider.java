package com.terminalvelocitycabbage.engine.client.particle;

import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.Collection;

/**
 * The solid world particles land on. Each game gives its own, for whatever its world is made of.
 */
@FunctionalInterface
public interface ParticleCollider {

    double EPSILON = 1e-4; // surfaces closer than this only touch, so a particle resting on one can slide along it

    /**
     * A solid box between two opposite corners, for {@link #boxes}
     */
    record Box(Vector3dc min, Vector3dc max) {

        public Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
            this(new Vector3d(minX, minY, minZ), new Vector3d(maxX, maxY, maxZ));
        }
    }

    /**
     * How far a particle can move along one axis before something stops it. What it is already inside shouldn't stop it, or a
     * particle that starts in something could never leave.
     * @param position The particle's center
     * @param radius Half the size of the box around it that collides
     * @param axis 0 for x, 1 for y, 2 for z
     * @param distance How far it wants to move, negative for the other way
     * @return Between 0 and distance
     */
    double sweep(Vector3dc position, float radius, int axis, double distance);

    /**
     * A world made of a few boxes, such as a test scene. Tests every box for each particle, so not for many
     */
    static ParticleCollider boxes(Collection<Box> boxes) {
        return (position, radius, axis, distance) -> {
            int a = (axis + 1) % 3, b = (axis + 2) % 3;
            double free = Math.abs(distance);
            for (var box : boxes) {
                if (position.get(a) + radius <= box.min().get(a) + EPSILON || position.get(a) - radius >= box.max().get(a) - EPSILON
                        || position.get(b) + radius <= box.min().get(b) + EPSILON || position.get(b) - radius >= box.max().get(b) - EPSILON) continue;
                double gap = distance > 0 ? box.min().get(axis) - position.get(axis) - radius : position.get(axis) - radius - box.max().get(axis);
                if (gap >= -EPSILON) free = Math.min(free, Math.max(0, gap));
            }
            return Math.copySign(free, distance);
        };
    }
}
