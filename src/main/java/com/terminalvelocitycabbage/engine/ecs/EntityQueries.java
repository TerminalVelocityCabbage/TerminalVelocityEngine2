package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Which of a manager's entities have which components, behind {@link Manager#getEntitiesWith} and {@link Manager#createView}. Each
 * query is built once, then kept in step as entities change
 */
final class EntityQueries {

    //A registered component type's entities, and the queries that ask for it: the only ones to update when an entity gains or loses it
    private record ComponentType(Set<Entity> entities, List<Query> queries) {}

    //The entities a query matches, and the view of them callers get, which they can't change
    private record Query(List<Class<? extends Component>> types, Set<Entity> entities, Set<Entity> result) {}

    //Concurrent sets throughout, so any thread can add or remove an entity while others iterate
    private final Map<Class<? extends Component>, ComponentType> componentTypes = new ConcurrentHashMap<>();
    private final Map<List<Class<? extends Component>>, Query> queries = new ConcurrentHashMap<>();
    //Narrowed queries by identifier, kept subsets of their queries (see EntityView)
    final Map<Identifier, EntityView> views = new ConcurrentHashMap<>();

    void register(Class<? extends Component> componentType) {
        componentTypes.putIfAbsent(componentType, new ComponentType(ConcurrentHashMap.newKeySet(), new CopyOnWriteArrayList<>()));
    }

    //Lists entity in every query it matches now that it has a component of componentType
    void add(Entity entity, Class<? extends Component> componentType) {
        var type = componentTypes.get(componentType);
        type.entities.add(entity);
        //Updated in place rather than dropped: entities spawn and despawn every frame while a world streams in, and rebuilding
        //each query over them on its next call cost more than the queries saved. Locked with find's build, so a query can't cache
        //a result this change made stale
        synchronized (queries) {
            for (var query : type.queries) if (entity.hasAll(query.types)) query.entities.add(entity);
        }
    }

    //Takes entity out of every query for componentType, before it loses its component of that type
    void remove(Entity entity, Class<? extends Component> componentType) {
        var type = componentTypes.get(componentType);
        type.entities.remove(entity);
        synchronized (queries) {
            for (var query : type.queries) query.entities.remove(entity);
        }
    }

    //Views only lose entities; whoever fills one decides what joins it. After entity lost its component, as a view takes any
    //entity that still has it
    void removeFromViews(Entity entity, Class<? extends Component> componentType) {
        for (var view : views.values()) if (view.query.contains(componentType)) view.entities.remove(entity);
    }

    //The entities with every one of types. A query's set is live and concurrent, so callers can iterate one while entities are
    //spawned, changed or freed, on this thread or others, and see each change or not
    @SafeVarargs
    final Set<Entity> find(Class<? extends Component>... types) {

        //The varargs array is the key as it is: no string is built per query, and callers never change it
        var key = Arrays.asList(types);
        var cached = queries.get(key);
        if (cached != null) return cached.result;

        //Early exit for unregistered components
        for (var type : types) if (!componentTypes.containsKey(type)) Log.crash("No component of type found: " + type);

        synchronized (queries) {
            var query = queries.get(key);
            if (query != null) return query.result; //another thread built it meanwhile

            //Walks only the smallest component's entities, checking the others' sets for each, instead of copying every set
            Set<Entity> smallest = Set.of(), matches = ConcurrentHashMap.newKeySet();
            for (var type : types) {
                var entities = componentTypes.get(type).entities;
                if (type == types[0] || entities.size() < smallest.size()) smallest = entities;
            }
            candidates:
            for (var entity : smallest) {
                for (var type : types) if (!componentTypes.get(type).entities.contains(entity)) continue candidates;
                matches.add(entity);
            }

            //Kept even when empty, so it isn't rebuilt on every call
            query = new Query(key, matches, Collections.unmodifiableSet(matches));
            queries.put(key, query);
            for (var type : types) componentTypes.get(type).queries.add(query);
            return query.result;
        }
    }
}
