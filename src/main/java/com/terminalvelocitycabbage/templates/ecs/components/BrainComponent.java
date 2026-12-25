package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ecs.Component;

// The brain an entity thinks with, ticked by the BrainSystem. Each entity needs its own: brains keep their entity's state
public class BrainComponent implements Component {

    private transient Brain brain;

    @Override
    public void setDefaults() {
        brain = null;
    }

    public Brain getBrain() {
        return brain;
    }

    public BrainComponent setBrain(Brain brain) {
        this.brain = brain;
        return this;
    }
}
