package com.terminalvelocitycabbage.templates.ai.behaviors;

import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ai.GroupBehavior;
import com.terminalvelocitycabbage.engine.ecs.Entity;

// Runs the first of its children, in order, that can start
public class FirstApplicable extends GroupBehavior<FirstApplicable> {

    public FirstApplicable(Behavior<?>... children) {
        super(children);
    }

    @Override
    protected Behavior<?> pick(Entity entity, Brain brain) {
        for (var child : children) if (child.tryStart(entity, brain)) return child;
        return null;
    }
}
