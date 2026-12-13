package com.terminalvelocitycabbage.templates.ai.behaviors;

import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ai.GroupBehavior;
import com.terminalvelocitycabbage.engine.ecs.Entity;

import java.util.stream.Collectors;

// Starts every child that can and runs until all of them stop, e.g. to give several behaviors one shared condition or cooldown
public class AllApplicable extends GroupBehavior<AllApplicable> {

    public AllApplicable(Behavior<?>... children) {
        super(children);
    }

    // Returns the last child started; the others run alongside it
    @Override
    protected Behavior<?> pick(Entity entity, Brain brain) {
        Behavior<?> started = null;
        for (var child : children) if (child.tryStart(entity, brain)) started = child;
        return started;
    }

    @Override
    protected boolean shouldKeepRunning(Entity entity, Brain brain) {
        return children.stream().anyMatch(Behavior::isRunning);
    }

    @Override
    protected void tick(Entity entity, Brain brain) {
        for (var child : children) if (child.isRunning()) child.tickOrStop(entity, brain);
        if (children.stream().noneMatch(Behavior::isRunning)) doStop(entity, brain);
    }

    @Override
    protected void stop(Entity entity, Brain brain) {
        for (var child : children) if (child.isRunning()) child.doStop(entity, brain);
        current = null;
    }

    @Override
    public String describe() {
        return getClass().getSimpleName() + " > " + children.stream().filter(Behavior::isRunning).map(Behavior::describe).collect(Collectors.joining(", "));
    }
}
