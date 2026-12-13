package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.ecs.Component;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.ecs.SerializableComponent;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.registry.Identifier;

public class EntityComponentRegistrationEvent extends Event {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "entity_component_registration");

    private Manager manager;

    public EntityComponentRegistrationEvent(Manager manager) {
        super(EVENT);
        this.manager = manager;
    }

    /**
     * Adds a component to the componentTypeSet
     * @param componentType the class of the component you wish to add to the pool
     * @param <T> The type of the component, must extend {@link Component}
     */
    public <T extends Component> void registerComponent(Class<T> componentType) {
        registerComponent(componentType, 0);
    }

    /**
     * Adds a component to the componentTypeSet
     * @param componentType the class of the component you wish to add to the pool
     * @param initialPoolSize The number of empty component to fill this pool with
     * @param <T> The type of the component, must extend {@link Component}
     */
    public <T extends Component> void registerComponent(Class<T> componentType, int initialPoolSize) {
        manager.registerComponent(componentType, initialPoolSize);
    }

    /**
     * Adds a component that is written with its entity, see {@link Manager#registerComponent(Class, Identifier)}
     * @param componentType the class of the component you wish to add to the pool
     * @param identifier what the component is written under
     * @param <T> The type of the component, must extend {@link SerializableComponent}
     */
    public <T extends SerializableComponent> void registerComponent(Class<T> componentType, Identifier identifier) {
        manager.registerComponent(componentType, identifier);
    }
}
