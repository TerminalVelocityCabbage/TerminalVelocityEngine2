package com.terminalvelocitycabbage.templates.ai;

import com.terminalvelocitycabbage.engine.ai.Sensor;
import com.terminalvelocitycabbage.engine.content.TomlFile.Table;

// Something brains in entity files can notice, named like type = "my_mod:nearby_players". Registered through SensorTypeRegistrationEvent, so a mod adds
// its own
@FunctionalInterface
public interface SensorType {

    // A new one with the settings its line has. brains reads what they name, such as memories and other behaviors
    Sensor<?> read(Table line, BrainReader brains);
}
