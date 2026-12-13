package com.terminalvelocitycabbage.templates.ai.behaviors;

import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ai.GroupBehavior;
import com.terminalvelocitycabbage.engine.ecs.Entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.ThreadLocalRandom;

// Runs one of its children picked at random, trying the others in random order if it can't start
public class OneRandom extends GroupBehavior<OneRandom> {

    public OneRandom(Behavior<?>... children) {
        super(children);
    }

    @Override
    protected Behavior<?> pick(Entity entity, Brain brain) {
        var shuffled = new ArrayList<>(children);
        Collections.shuffle(shuffled, ThreadLocalRandom.current());
        for (var child : shuffled) if (child.tryStart(entity, brain)) return child;
        return null;
    }
}
