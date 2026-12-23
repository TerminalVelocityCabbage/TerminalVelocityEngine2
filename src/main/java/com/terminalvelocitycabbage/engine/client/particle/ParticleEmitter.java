package com.terminalvelocitycabbage.engine.client.particle;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Emits an effect continuously at its rate until stopped, from {@link ParticleManager#start}. Can be moved or stopped from any
 * thread.
 */
public final class ParticleEmitter {

    final ParticleEmission emission;
    private volatile Vector3dc position; // replaced whole, so the updating thread never reads half a move
    private volatile boolean stopped;
    private float due; // particles owed, whole and part

    ParticleEmitter(ParticleEmission emission) {
        this.emission = emission;
        this.position = emission.position;
    }

    public void moveTo(Vector3dc position) {
        this.position = new Vector3d(position);
    }

    /**
     * Stops emitting. Particles already out live on
     */
    public void stop() {
        stopped = true;
    }

    public boolean isStopped() {
        return stopped;
    }

    // How many particles to emit for this much time
    int advance(float seconds) {
        emission.position.set(position);
        due += emission.effect.rate * seconds;
        int count = (int) due;
        due -= count;
        return count;
    }
}
