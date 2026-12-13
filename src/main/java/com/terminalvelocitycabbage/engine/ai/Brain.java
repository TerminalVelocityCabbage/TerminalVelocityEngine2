package com.terminalvelocitycabbage.engine.ai;

import com.terminalvelocitycabbage.engine.ecs.Entity;
import org.joml.Vector3fc;
import org.joml.Vector3ic;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// What one entity senses, remembers and does. Sensors write memories; behaviors, grouped into activities, act on them. Build one
// per entity (they hold that entity's state) and tick it at a fixed rate, e.g. through a BrainComponent and the BrainSystem
public class Brain {

    private final List<Sensor<?>> sensors;
    private final ActivityGroup core, idle;
    private final List<ActivityGroup> activities; // tried in this order before falling back to idle
    private final Map<MemoryType<?>, Memory> memories = new LinkedHashMap<>(); // in the order first set, for stable debug views
    private Entity owner; // the entity this brain thinks for, from its first tick; memories of entities are its relationships
    private ActivityGroup current;
    private long ticks;

    private record Memory(Object value, long expiresAt) {} // value is null for a memory of entities, which its relationship holds

    private Brain(Builder builder) {
        sensors = List.copyOf(builder.sensors);
        core = builder.core;
        idle = builder.idle;
        activities = List.copyOf(builder.activities);
        current = idle;
    }

    public static Builder builder() {
        return new Builder();
    }

    // Forgets expired memories, runs due sensors, starts whichever behaviors of the core and current activities can, ticks the
    // running ones, then picks the activity for the next tick
    public void tick(Entity entity) {
        owner = entity;
        ticks++;
        memories.entrySet().stream().filter(entry -> entry.getValue().expiresAt <= ticks).map(Map.Entry::getKey).toList().forEach(this::clearMemory);
        for (var sensor : sensors) sensor.tick(entity, this);
        for (var behavior : core.getBehaviors()) if (!behavior.isRunning()) behavior.tryStart(entity, this);
        for (var behavior : current.getBehaviors()) if (!behavior.isRunning()) behavior.tryStart(entity, this);
        for (var behavior : core.getBehaviors()) if (behavior.isRunning()) behavior.tickOrStop(entity, this);
        for (var behavior : current.getBehaviors()) if (behavior.isRunning()) behavior.tickOrStop(entity, this);
        updateActivity(entity);
    }

    // Switches to the first activity whose memories are all present, else idle, stopping what the old one was running
    private void updateActivity(Entity entity) {
        var next = idle;
        for (var group : activities) {
            if (group.getRequired().stream().allMatch(this::hasMemory)) {
                next = group;
                break;
            }
        }
        if (next == current) return;
        for (var behavior : current.getBehaviors()) if (behavior.isRunning()) behavior.doStop(entity, this);
        current.getClearedWhenStopped().forEach(this::clearMemory);
        current = next;
    }

    // Ticks this brain has run, the clock behaviors and sensors time themselves by
    public long getTicks() {
        return ticks;
    }

    public Activity getActivity() {
        return current.getActivity();
    }

    // A memory of entities is a read-only live view, without those freed since it was set, and null once none are left
    @SuppressWarnings("unchecked")
    public <T> T getMemory(MemoryType<T> type) {
        var memory = memories.get(type);
        if (memory == null) return null;
        if (!type.holdsEntities()) return (T) memory.value;
        var entities = owner.getManager().getAllEntitiesThat(owner, type.relationship());
        return entities.isEmpty() ? null : (T) Collections.unmodifiableSet(entities);
    }

    public boolean hasMemory(MemoryType<?> type) {
        return getMemory(type) != null;
    }

    // Remembers value until it is replaced or cleared; null clears it
    public <T> void setMemory(MemoryType<T> type, T value) {
        setMemory(type, value, Long.MAX_VALUE);
    }

    // Remembers value for the given number of ticks; null clears it. Entities are kept as relationships from the owner, so a brain
    // must have ticked once (which tells it its owner) before it remembers any
    @SuppressWarnings("unchecked")
    public <T> void setMemory(MemoryType<T> type, T value, long ticks) {
        if (type.holdsEntities() && value != null && owner == null) throw new IllegalStateException("Tick the brain once before remembering entities in " + type.identifier());
        // copied before clearing, since value may be this memory's own live view
        var entities = type.holdsEntities() && value != null ? List.copyOf((Set<Entity>) value) : List.<Entity>of();
        clearMemory(type);
        if (value == null) return;
        for (var entity : entities) owner.getManager().addRelationship(owner, type.relationship(), entity);
        memories.put(type, new Memory(type.holdsEntities() ? null : value, ticks == Long.MAX_VALUE ? Long.MAX_VALUE : this.ticks + ticks));
    }

    public void clearMemory(MemoryType<?> type) {
        if (memories.remove(type) != null && type.holdsEntities()) owner.getManager().clearRelationships(owner, type.relationship());
    }

    // Everything this brain is doing, as text: its activity, each sensor with its next scan and what it writes, each memory with the
    // ticks it has left (if it expires), and the running behaviors of the core and current activities
    public BrainDebugInfo debugInfo() {
        var sensorLines = sensors.stream().map(sensor -> sensor.describe() + " (scans in " + Math.max(0, sensor.getNextScan() - ticks) + "t) -> "
                + sensor.getMemories().stream().map(type -> type.identifier().name()).collect(Collectors.joining(", "))).toList();
        var memoryLines = memories.entrySet().stream().filter(entry -> hasMemory(entry.getKey())).map(entry -> entry.getKey().identifier().name() + " = " + describe(getMemory(entry.getKey()))
                + (entry.getValue().expiresAt == Long.MAX_VALUE ? "" : " (" + (entry.getValue().expiresAt - ticks) + "t left)")).toList();
        var behaviorLines = new ArrayList<String>();
        for (var behavior : core.getBehaviors()) if (behavior.isRunning()) behaviorLines.add(behavior.describe());
        for (var behavior : current.getBehaviors()) if (behavior.isRunning()) behaviorLines.add(behavior.describe());
        return new BrainDebugInfo(current.getActivity().identifier().name(), sensorLines, memoryLines, behaviorLines);
    }

    // A memory value as short text: entities by the start of their id, vectors rounded, collections by size and first few elements
    public static String describe(Object value) {
        return switch (value) {
            case Entity entity -> "entity " + entity.getID().toString().substring(0, 8);
            case Vector3fc vector -> String.format("%.1f %.1f %.1f", vector.x(), vector.y(), vector.z());
            case Vector3ic vector -> vector.x() + " " + vector.y() + " " + vector.z();
            case Collection<?> collection -> collection.size() + " " + collection.stream().limit(3).map(Brain::describe).toList()
                    + (collection.size() > 3 ? "..." : "");
            default -> String.valueOf(value);
        };
    }

    public static class Builder {

        private final List<Sensor<?>> sensors = new ArrayList<>();
        private final ActivityGroup core = ActivityGroup.of(Activity.CORE), idle = ActivityGroup.of(Activity.IDLE);
        private final List<ActivityGroup> activities = new ArrayList<>();

        private Builder() {
        }

        // Scanned in this order each tick, before any behavior
        public Builder sensors(Sensor<?>... sensors) {
            this.sensors.addAll(List.of(sensors));
            return this;
        }

        // Behaviors that run whatever the current activity is, e.g. following the walk target others set
        public Builder core(Behavior<?>... behaviors) {
            core.behaviors(behaviors);
            return this;
        }

        // Behaviors for when no other activity's requirements hold
        public Builder idle(Behavior<?>... behaviors) {
            idle.behaviors(behaviors);
            return this;
        }

        // Another activity; those added first take priority when several could run
        public Builder activity(ActivityGroup group) {
            activities.add(group);
            return this;
        }

        public Brain build() {
            return new Brain(this);
        }
    }
}
