package com.terminalvelocitycabbage.engine.registry;

import com.terminalvelocitycabbage.engine.event.RegistryEvent;

public abstract class Register<T> {

    Registry<T> registry;

    public abstract Registry<T> register(RegistryEvent<T> event);

    public Registry<T> getRegistry() {
        return registry;
    }

}
