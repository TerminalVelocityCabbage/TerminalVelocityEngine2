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
    private Class<? extends Component>[] components = new Class[0];
    private float radius = 16;
    private Predicate<Entity> filter = entity -> true;

    public NearbyEntitiesSensor() {
        this(NEARBY_ENTITIES);
    }

    protected NearbyEntitiesSensor(MemoryType<Set<Entity>> memory) {
        super(memory);
        this.memory = memory;
    }

    // Only entities with all these components
    @SafeVarargs
    public final NearbyEntitiesSensor with(Class<? extends Component>... components) {
        this.components = components;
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

    // Through the manager's spatial index, which checks only the cells around the entity once a SpatialIndexSystem has run
    @Override
    protected void scan(Entity entity, Brain brain) {
        var found = new HashSet<Entity>();
        entity.getManager().forEachWithin(entity.getComponent(PositionComponent.class).getPosition(), radius, other -> {
            if (other != entity && hasComponents(other) && filter.test(other)) found.add(other);
        });
        brain.setMemory(memory, found.isEmpty() ? null : found);
    }

    private boolean hasComponents(Entity entity) {
        for (var component : components) if (!entity.hasComponent(component)) return false;
        return true;
    }
}
