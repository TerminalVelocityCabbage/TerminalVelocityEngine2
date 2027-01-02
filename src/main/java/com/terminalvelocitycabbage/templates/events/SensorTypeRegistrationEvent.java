package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.event.RegistryEvent;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Register;
import com.terminalvelocitycabbage.templates.ai.SensorType;

// Registers the sensors that brains in files can name. Publish it before reading any
public class SensorTypeRegistrationEvent extends RegistryEvent<SensorType> {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "sensor_type_registration");

    public SensorTypeRegistrationEvent(Register<SensorType> register) {
        super(EVENT, register);
    }
}
