package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.ecs.Component;
import com.terminalvelocitycabbage.engine.ecs.EntityView;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.ecs.System;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.registry.Identifier;

public class EntitySystemRegistrationEvent extends Event {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "entity_system_registration");

    private Manager manager;

    public EntitySystemRegistrationEvent(Manager manager) {
        super(EVENT);
        this.manager = manager;
    }

    /**
     * Creates and registers a system of class type specified
     *
     * @param systemClass The class for the type of system you wish to create
     * @param <T> The class for the type of system you want to create
     * @return The system you just created
     */
    public <T extends System> T createSystem(Class<T> systemClass) {
        return manager.createSystem(systemClass);
    }

    /**
     * Creates a view for systems to be narrowed to, see {@link Manager#createView(Identifier, Class[])}
     */
    @SafeVarargs
    public final EntityView createView(Identifier identifier, Class<? extends Component>... componentTypes) {
        return manager.createView(identifier, componentTypes);
    }
}
