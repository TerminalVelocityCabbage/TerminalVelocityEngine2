package com.terminalvelocitycabbage.engine.client.particle;

import org.joml.Vector3f;

/**
 * Moves a particle by a function of time, on top of where its velocity and influences take it. The path isn't collided with
 * anything, since it says where the particle is rather than how it moves.
 */
@FunctionalInterface
public interface ParticleMotion {

    /**
     * @param particle The particle to place; its age is in seconds, and its seed (0 to 1) sets it apart from the others
     * @param dest Where to write how far it is drawn from its simulated position
     */
    void offset(Particle particle, Vector3f dest);
}
