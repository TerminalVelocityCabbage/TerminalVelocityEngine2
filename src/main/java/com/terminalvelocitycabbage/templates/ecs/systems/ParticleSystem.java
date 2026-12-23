package com.terminalvelocitycabbage.templates.ecs.systems;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.ecs.System;

/**
 * Moves the client's particles on each frame. Add it to a routine of the render graph, ahead of the node that draws them.
 */
public class ParticleSystem extends System {

    /**
     * @param deltaTime The time in milliseconds since the last update
     */
    @Override
    public void update(Manager manager, float deltaTime) {
        ClientBase.getInstance().getParticleManager().update(deltaTime / 1000f);
    }
}
