package com.terminalvelocitycabbage.templates.ecs.systems;

import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.ecs.System;
import com.terminalvelocitycabbage.templates.ecs.components.DynamicComponent;
import com.terminalvelocitycabbage.templates.ecs.components.PositionComponent;
import com.terminalvelocitycabbage.templates.ecs.components.VelocityComponent;
import org.joml.Vector3f;

/**
 * Accelerates the {@link VelocityComponent} of every entity with a {@link PositionComponent} and {@link DynamicComponent}
 * by gravity, scaled per entity. Moving the entity by its velocity is left to the game, which usually resolves collisions
 * at the same time.
 */
public class GravitySystem extends System {

    private final Vector3f gravity = new Vector3f(0, -9.81f, 0); //In units per second squared

    /**
     * @return The mutable gravity acceleration in units per second squared, earth's by default
     */
    public Vector3f getGravity() {
        return gravity;
    }

    /**
     * @param deltaTime The time in milliseconds since the last update
     */
    @Override
    public void update(Manager manager, float deltaTime) {
        float seconds = deltaTime / 1000f;
        manager.getEntitiesWith(PositionComponent.class, DynamicComponent.class, VelocityComponent.class).forEach(entity -> {
            float scale = entity.getComponent(DynamicComponent.class).getGravityScale();
            entity.getComponent(VelocityComponent.class).getVelocity().fma(seconds * scale, gravity);
        });
    }
}
