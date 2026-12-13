package com.terminalvelocitycabbage.engine.ai;

import com.terminalvelocitycabbage.engine.ecs.Entity;

import java.util.List;

// A behavior that runs others: subclasses decide which of its children start. It has no timeout of its own, starts only when a
// child does and stops when that child stops, so the children's own conditions, runtimes and cooldowns apply
public abstract class GroupBehavior<B extends GroupBehavior<B>> extends Behavior<B> {

    protected final List<Behavior<?>> children;
    protected Behavior<?> current; // the child this group is running, null while stopped

    protected GroupBehavior(Behavior<?>... children) {
        this.children = List.of(children);
        noTimeout();
    }

    // Starts one child and returns it, or null if none can start
    protected abstract Behavior<?> pick(Entity entity, Brain brain);

    @Override
    protected boolean canStart(Entity entity, Brain brain) {
        return (current = pick(entity, brain)) != null;
    }

    @Override
    protected boolean shouldKeepRunning(Entity entity, Brain brain) {
        return current != null && current.isRunning();
    }

    @Override
    protected void tick(Entity entity, Brain brain) {
        current.tickOrStop(entity, brain);
        if (!current.isRunning()) doStop(entity, brain);
    }

    @Override
    protected void stop(Entity entity, Brain brain) {
        if (current != null && current.isRunning()) current.doStop(entity, brain);
        current = null;
    }

    public List<Behavior<?>> getChildren() {
        return children;
    }

    @Override
    public String describe() {
        return current == null ? super.describe() : super.describe() + " > " + current.describe();
    }
}
