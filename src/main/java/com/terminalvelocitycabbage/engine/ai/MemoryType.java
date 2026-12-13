package com.terminalvelocitycabbage.engine.ai;

import com.terminalvelocitycabbage.engine.ecs.Entity;
import com.terminalvelocitycabbage.engine.registry.Identifiable;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.Set;

// A kind of memory, of which a brain holds at most one value. Typed, so sensors and behaviors share it without casts; declare one
// as a constant next to the sensors and behaviors that use it, and register it (MemoryTypeRegistrationEvent).
// A memory of entities (entities()) is kept as an ECS relationship named relationship(), from the remembering entity to each one it
// remembers: an entity drops out of every memory as it is freed, and Manager.getAllEntitiesThat(relationship(), entity) finds
// whoever remembers it
public record MemoryType<T>(Identifier identifier, boolean holdsEntities) implements Identifiable {

    public static <T> MemoryType<T> of(String namespace, String name) {
        return new MemoryType<>(new Identifier(namespace, "memory", name), false);
    }

    // A memory of a set of entities, e.g. those a sensor found or the one a behavior targets
    public static MemoryType<Set<Entity>> entities(String namespace, String name) {
        return new MemoryType<>(new Identifier(namespace, "memory", name), true);
    }

    // The relationship type a memory of entities is kept as
    public String relationship() {
        return identifier.toString();
    }

    @Override
    public Identifier getIdentifier() {
        return identifier;
    }
}
