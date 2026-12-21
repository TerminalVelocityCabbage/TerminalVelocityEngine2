package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * A query narrowed as work goes on: the entities matching its component types that one stage picked out (those in view, those near
 * a player, ...) for later systems to work on instead of every match, see {@link System#narrowTo(EntityView)}. Created with
 * {@link Manager#createView(Identifier, Class[])}.
 * <p>
 * Whoever fills it either starts from every match ({@link #fill()}) and narrows ({@link #removeIf(Predicate)}), or, given a cheaper
 * source than the whole query (a spatial structure), clears it and adds. It stays a subset of the query: an entity that loses one of
 * its components, or is freed, leaves it at once, so it never holds an entity pooled and reused since. Concurrent like query results
 */
public class EntityView implements Iterable<Entity> {

    private final Manager manager;
    final List<Class<? extends Component>> query;
    private final Class<? extends Component>[] queryTypes;
    final Set<Entity> entities = ConcurrentHashMap.newKeySet();

    @SafeVarargs
    EntityView(Manager manager, Class<? extends Component>... queryTypes) {
        this.manager = manager;
        this.queryTypes = queryTypes;
        query = List.of(queryTypes);
    }

    /**
     * Resets the view to every entity matching its query, to be narrowed from there
     */
    public void fill() {
        entities.clear();
        entities.addAll(manager.getEntitiesWith(queryTypes));
    }

    /**
     * Adds an entity, if it matches the view's query
     */
    public void add(Entity entity) {
        if (Manager.hasAll(entity, query)) entities.add(entity);
    }

    /**
     * Narrows the view: drops each entity filter accepts
     */
    public void removeIf(Predicate<Entity> filter) {
        entities.removeIf(filter);
    }

    public void clear() {
        entities.clear();
    }

    public boolean contains(Entity entity) {
        return entities.contains(entity);
    }

    public int size() {
        return entities.size();
    }

    public boolean isEmpty() {
        return entities.isEmpty();
    }

    @Override
    public Iterator<Entity> iterator() {
        return entities.iterator();
    }
}
