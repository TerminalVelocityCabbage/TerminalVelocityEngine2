package com.terminalvelocitycabbage.templates.ai.behaviors;

import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ecs.Entity;

import java.util.function.BiConsumer;

// Runs a callback once when it starts, for one-off actions that don't merit a class of their own; combine with startCondition
// and cooldownFor
public class CustomBehavior extends Behavior<CustomBehavior> {

    private final BiConsumer<Entity, Brain> action;

    public CustomBehavior(BiConsumer<Entity, Brain> action) {
        this.action = action;
    }

    @Override
    protected void start(Entity entity, Brain brain) {
        action.accept(entity, brain);
    }
}
