package com.terminalvelocitycabbage.engine.event;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.*;

public class RegistryEvent<T> extends Event {

    Register<T> register;
    Registry<T> registry;

    public RegistryEvent(Identifier name, Registry<T> registry) {
        super(name);
        this.registry = registry;
    }

    public RegistryEvent(Identifier name, Register<T> register) {
        super(name);
        this.register = register;
        this.registry = register.getRegistry();
    }

    public Registry<T> executeRegister() {
        if (register == null)
            throw new RuntimeException("This event was not created with a register, and thus can't be executed.");
        register.register(this);
        return registry;
    }

    public RegistryPair<T> register(Identifier identifier, T item) {
        return registry.getAndRegister(identifier, item);
    }

    public RegistryPair<T> register(T item) {
        if (item instanceof Identifiable) {
            return registry.getAndRegister(item);
        } else {
            Log.crash("Cannot register item " + item.getClass().getName() + " since it does not implement Identifiable. Use method with explicit identifier instead.");
        }
        return null;
    }

    public Registry<T> getRegistry() {
        return registry;
    }
}
