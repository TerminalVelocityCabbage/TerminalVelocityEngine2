package com.terminalvelocitycabbage.templates.ai;

import com.terminalvelocitycabbage.engine.content.TomlFile.Table;
import com.terminalvelocitycabbage.engine.ecs.Entity;

import java.util.function.Predicate;

// Something a behavior can wait for, as a key of its when, such as energy = { min = 0.5 }. Registered through ConditionTypeRegistrationEvent, so a mod adds its
// own, which files write with its namespace
@FunctionalInterface
public interface ConditionType {

    // Reads what key is set to
    Predicate<Entity> read(Table when, String key, BrainReader brains);
}
