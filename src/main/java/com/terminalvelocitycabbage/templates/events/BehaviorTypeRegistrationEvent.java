package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.event.RegistryEvent;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Register;
import com.terminalvelocitycabbage.templates.ai.BehaviorType;

// Registers the behaviors that brains in files can name. Publish it before reading any
public class BehaviorTypeRegistrationEvent extends RegistryEvent<BehaviorType> {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "behavior_type_registration");

    public BehaviorTypeRegistrationEvent(Register<BehaviorType> register) {
        super(EVENT, register);
    }
}
