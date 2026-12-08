package com.terminalvelocitycabbage.engine.registry;

import com.terminalvelocitycabbage.engine.event.RegistryEvent;

public abstract class Register<T> {

    private final Registry<T> registry;

    // Backed by a plain registry by default
    protected Register() {
        this(new Registry<>());
    }

    // Lets subclasses supply a specialized Registry implementation
    protected Register(Registry<T> registry) {
        this.registry = registry;
    }

    public abstract Registry<T> register(RegistryEvent<T> event);

    public Registry<T> getRegistry() {
        return registry;
    }

}
