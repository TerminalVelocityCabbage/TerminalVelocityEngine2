package com.terminalvelocitycabbage.templates.ai.behaviors;

import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ai.GroupBehavior;
import com.terminalvelocitycabbage.engine.ecs.Entity;

// Runs its children one after another, starting each as the one before it stops. The sequence ends early if the next child
// can't start, and begins again from the first child next time
public class Sequential extends GroupBehavior<Sequential> {

    private int next; // index of the child to start next

    public Sequential(Behavior<?>... children) {
        super(children);
    }

    @Override
    protected Behavior<?> pick(Entity entity, Brain brain) {
        return next < children.size() && children.get(next).tryStart(entity, brain) ? children.get(next++) : null;
    }

    @Override
    protected void tick(Entity entity, Brain brain) {
        current.tickOrStop(entity, brain);
        if (!current.isRunning() && (current = pick(entity, brain)) == null) doStop(entity, brain);
    }

    @Override
    protected void stop(Entity entity, Brain brain) {
        super.stop(entity, brain);
        next = 0;
    }
}
