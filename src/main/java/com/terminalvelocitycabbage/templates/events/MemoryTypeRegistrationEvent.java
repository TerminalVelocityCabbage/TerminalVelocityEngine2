package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.ai.MemoryType;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.event.RegistryEvent;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;

// Registers the memory types brains use, so they can be found by identifier. A memory of entities also registers the relationship
// type it is kept as with the entrypoint's manager, which only allows that during init
public class MemoryTypeRegistrationEvent extends RegistryEvent<MemoryType<?>> {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "memory_type_registration");

    private final Manager manager;

    public MemoryTypeRegistrationEvent(Registry<MemoryType<?>> registry, Manager manager) {
        super(EVENT, registry);
        this.manager = manager;
    }

    public <T> MemoryType<T> registerMemoryType(MemoryType<T> type) {
        register(type);
        if (type.holdsEntities()) manager.registerRelationshipType(type.relationship());
        return type;
    }
}
