package com.terminalvelocitycabbage.templates.ai.sensors;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ai.MemoryType;
import com.terminalvelocitycabbage.engine.ai.Sensor;
import com.terminalvelocitycabbage.engine.ecs.Component;
import com.terminalvelocitycabbage.engine.ecs.Entity;
import com.terminalvelocitycabbage.templates.ecs.components.PositionComponent;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

// Remembers the other entities within radius that have a position plus every component given to with() and pass matching(); clears
// the memory when there are none. Writes NEARBY_ENTITIES (register it to use it), or the memory of entities a subclass names
public class NearbyEntitiesSensor extends Sensor<NearbyEntitiesSensor> {

    public static final MemoryType<Set<Entity>> NEARBY_ENTITIES = new MemoryType<>(TerminalVelocityEngine.identifierOf("memory", "nearby_entities"), true);

    private final MemoryType<Set<Entity>> memory;
    private Class<? extends Component>[] components = query();
    private float radius = 16;
    private Predicate<Entity> filter = entity -> true;

    public NearbyEntitiesSensor() {
        this(NEARBY_ENTITIES);
    }

    protected NearbyEntitiesSensor(MemoryType<Set<Entity>> memory) {
        super(memory);
        this.memory = memory;
    }

    // Only entities with all these components; the query goes through the manager, so it costs nothing for entities without them
    @SafeVarargs
    public final NearbyEntitiesSensor with(Class<? extends Component>... components) {
        this.components = query(components);
        return this;
    }

    public NearbyEntitiesSensor radius(float radius) {
        this.radius = radius;
        return this;
    }

    public NearbyEntitiesSensor matching(Predicate<Entity> filter) {
        this.filter = filter;
        return this;
    }

    @Override
    protected void scan(Entity entity, Brain brain) {
        var origin = entity.getComponent(PositionComponent.class).getPosition();
        var found = new HashSet<Entity>();
        for (var other : entity.getManager().getEntitiesWith(components)) {
            if (other != entity && other.getComponent(PositionComponent.class).getPosition().distanceSquared(origin) <= radius * radius && filter.test(other)) found.add(other);
        }
        brain.setMemory(memory, found.isEmpty() ? null : found);
    }

    // PositionComponent followed by components, as one query
    @SafeVarargs
    @SuppressWarnings("unchecked")
    private static Class<? extends Component>[] query(Class<? extends Component>... components) {
        var query = new Class[components.length + 1];
        query[0] = PositionComponent.class;
        System.arraycopy(components, 0, query, 1, components.length);
        return query;
    }
}
