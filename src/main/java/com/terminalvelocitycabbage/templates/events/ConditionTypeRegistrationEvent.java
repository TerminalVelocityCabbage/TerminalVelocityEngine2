package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.event.RegistryEvent;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Register;
import com.terminalvelocitycabbage.templates.ai.ConditionType;

// Registers the conditions that brains in files can name. Publish it before reading any
public class ConditionTypeRegistrationEvent extends RegistryEvent<ConditionType> {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "condition_type_registration");

    public ConditionTypeRegistrationEvent(Register<ConditionType> register) {
        super(EVENT, register);
    }
}
