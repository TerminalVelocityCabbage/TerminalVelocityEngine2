package com.terminalvelocitycabbage.templates.ai;

import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.content.TomlFile.Table;

// Something brains in entity files can do, named like type = "my_mod:wander". Registered through BehaviorTypeRegistrationEvent, so a
// mod adds its own
@FunctionalInterface
public interface BehaviorType {

    // A new one with the settings its line has. brains reads what they name, such as memories and other behaviors. What every
    // behavior can be given, such as when, is left to BrainReader
    Behavior<?> read(Table line, BrainReader brains);
}
