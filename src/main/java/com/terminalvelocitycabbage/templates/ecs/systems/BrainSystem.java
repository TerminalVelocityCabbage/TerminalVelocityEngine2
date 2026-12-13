package com.terminalvelocitycabbage.templates.ecs.systems;

import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.ecs.System;
import com.terminalvelocitycabbage.templates.ecs.components.BrainComponent;

/**
 * Ticks the brain of every entity with a {@link BrainComponent} once per update. Brains count time in ticks, so run it at a fixed
 * rate, e.g. from a server's tick.
 */
public class BrainSystem extends System {

    @Override
    public void update(Manager manager, float deltaTime) {
        manager.getEntitiesWith(BrainComponent.class).forEach(entity -> {
            var brain = entity.getComponent(BrainComponent.class).getBrain();
            if (brain != null) brain.tick(entity);
        });
    }
}
