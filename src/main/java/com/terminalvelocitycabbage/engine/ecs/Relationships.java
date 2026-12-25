package com.terminalvelocitycabbage.engine.ecs;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The relationships between a manager's entities, by type and then entity, kept both ways so either end finds the other. Behind
 * {@link Manager#addRelationship} and the methods around it, which describe what each of these does
 */
final class Relationships {

    final Map<String, Map<Entity, Set<Entity>>> forward = new ConcurrentHashMap<>(), inverse = new ConcurrentHashMap<>();

    void register(String type) {
        forward.put(type, new ConcurrentHashMap<>());
        inverse.put(type, new ConcurrentHashMap<>());
    }

    void add(Entity from, String type, Entity to) {
        registered(forward, type).computeIfAbsent(from, _ -> ConcurrentHashMap.newKeySet()).add(to);
        registered(inverse, type).computeIfAbsent(to, _ -> ConcurrentHashMap.newKeySet()).add(from);
    }

    void remove(Entity from, String type, Entity to) {
        of(forward, type, from).remove(to);
        of(inverse, type, to).remove(from);
    }

    //Every relationship of a type that entity has toward others
    void clear(Entity entity, String type) {
        clear(forward, inverse, type, entity);
    }

    //Every relationship an entity is part of, either way
    void forget(Entity entity) {
        for (var type : forward.keySet()) {
            clear(forward, inverse, type, entity);
            clear(inverse, forward, type, entity);
        }
    }

    private static void clear(Map<String, Map<Entity, Set<Entity>>> direction, Map<String, Map<Entity, Set<Entity>>> opposite, String type, Entity entity) {
        var others = registered(direction, type).remove(entity);
        if (others != null) for (var other : others) of(opposite, type, other).remove(entity);
    }

    //The entities at the other end of entity's relationships of a type, in one direction
    static Set<Entity> of(Map<String, Map<Entity, Set<Entity>>> direction, String type, Entity entity) {
        return registered(direction, type).getOrDefault(entity, Collections.emptySet());
    }

    //A registered relationship type's map, failing with its name instead of a NullPointerException for an unregistered one
    private static Map<Entity, Set<Entity>> registered(Map<String, Map<Entity, Set<Entity>>> direction, String type) {
        var map = direction.get(type);
        if (map == null) throw new IllegalArgumentException("Unregistered relationship type: " + type);
        return map;
    }
}
