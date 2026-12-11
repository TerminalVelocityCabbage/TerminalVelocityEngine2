package com.terminalvelocitycabbage.engine.registry;

/**
 * Represents a result from a registration used for doing things with data as it's being registered
 * @param <T> The type of object that this pair was registered under
 */
public class RegistryPair<T> {

    private final Identifier identifier;
    private final T element;

    /**
     * @param id the registration's identifier
     * @param value the registration's value
     */
    public RegistryPair(Identifier id, T value) {
        this.identifier = id;
        this.element = value;
    }

    /**
     * @return The identifier that was used to register this registration
     */
    public Identifier getIdentifier() {
        return identifier;
    }

    /**
     * @return The value associated with this registration
     */
    public T getElement() {
        return element;
    }

    @Override
    public String toString() {
        return "RegistryPair{identifier=" + identifier + ", element=" + element + '}';
    }
}
