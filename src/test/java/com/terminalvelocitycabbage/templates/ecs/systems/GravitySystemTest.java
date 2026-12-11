package com.terminalvelocitycabbage.templates.ecs.systems;

import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.templates.ecs.components.DynamicComponent;
import com.terminalvelocitycabbage.templates.ecs.components.PositionComponent;
import com.terminalvelocitycabbage.templates.ecs.components.VelocityComponent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class GravitySystemTest {

    @Test
    void acceleratesOnlyDynamicEntitiesByScaledGravity() {
        var manager = new Manager();
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        manager.registerComponent(DynamicComponent.class);
        var gravity = manager.createSystem(GravitySystem.class);
        gravity.getGravity().set(0, -10, 0);

        var falling = manager.createEntity();
        falling.addComponent(PositionComponent.class);
        falling.addComponent(VelocityComponent.class);
        falling.addComponent(DynamicComponent.class).setGravityScale(2);
        var still = manager.createEntity();
        still.addComponent(PositionComponent.class);
        still.addComponent(VelocityComponent.class);

        gravity.update(manager, 500); // half a second

        assertEquals(-10, falling.getComponent(VelocityComponent.class).getVelocity().y, 1e-5);
        assertEquals(0, still.getComponent(VelocityComponent.class).getVelocity().y);
    }
}
