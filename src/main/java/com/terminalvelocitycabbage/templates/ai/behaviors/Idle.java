package com.terminalvelocitycabbage.templates.ai.behaviors;

import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ecs.Entity;

// Does nothing for its runtime (set it with runFor), e.g. as the pause between wanders in a OneRandom
public class Idle extends Behavior<Idle> {

    @Override
    protected boolean shouldKeepRunning(Entity entity, Brain brain) {
        return true;
    }
}
