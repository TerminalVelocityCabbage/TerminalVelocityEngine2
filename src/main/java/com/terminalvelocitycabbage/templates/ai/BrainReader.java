package com.terminalvelocitycabbage.templates.ai;

import com.terminalvelocitycabbage.engine.ai.Activity;
import com.terminalvelocitycabbage.engine.ai.ActivityGroup;
import com.terminalvelocitycabbage.engine.ai.Behavior;
import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ai.MemoryType;
import com.terminalvelocitycabbage.engine.content.Property;
import com.terminalvelocitycabbage.engine.content.TomlFile;
import com.terminalvelocitycabbage.engine.content.TomlFile.Table;
import com.terminalvelocitycabbage.engine.ecs.Entity;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.templates.ecs.components.BrainComponent;

import java.util.Set;
import java.util.function.Predicate;

// Makes brains from files (docs/ai.md), a new one for each entity, as they keep its state. Behavior, sensor and condition types read their own settings with
// the help of what is here. Conditions can be named without their namespace if it is the given one
public record BrainReader(String namespace, Registry<SensorType> sensors, Registry<BehaviorType> behaviors, Registry<ConditionType> conditions, Registry<MemoryType<?>> memories) {

    private static final Property TICKS = new Property(60, 1, 1_000_000, true);

    public Brain read(Table file) {
        var brain = Brain.builder();
        for (var line : file.entries("sensors", "type")) {
            brain.sensors(line.registered("type", line.string("type", null), "sensor_type", sensors).read(line, this));
            line.finish();
        }
        brain.core(behaviors(file, "core")).idle(behaviors(file, "idle"));
        for (var activity : file.tables("activity")) {
            brain.activity(ActivityGroup.of(new Activity(Identifier.fromString(activity.string("name", null), "activity")), behaviors(activity, "behaviors"))
                    .requires(memories(activity, "needs")).clearsWhenStopped(memories(activity, "clears")));
            activity.finish();
        }
        file.finish();
        return brain.build();
    }

    // Each of a list, in order, one without settings being just its type
    public Behavior<?>[] behaviors(Table file, String key) {
        return file.entries(key, "type").stream().map(this::behavior).toArray(Behavior<?>[]::new);
    }

    private Behavior<?> behavior(Table line) {
        var behavior = line.registered("type", line.string("type", null), "behavior_type", behaviors).read(line, this);
        if (line.has("ticks")) {
            var ticks = line.range("ticks", TICKS);
            behavior.runFor((int) ticks.min(), (int) ticks.max());
        }
        if (line.has("cooldown")) {
            var cooldown = line.range("cooldown", TICKS);
            behavior.cooldownFor((int) cooldown.min(), (int) cooldown.max());
        }
        if (line.has("when") || line.has("unless")) behavior.startCondition(allowed(line));
        if (line.has("clears")) {
            var cleared = memories(line, "clears");
            behavior.whenStopping(entity -> {
                for (var memory : cleared) entity.getComponent(BrainComponent.class).getBrain().clearMemory(memory);
            });
        }
        line.finish();
        return behavior;
    }

    private Predicate<Entity> allowed(Table line) {
        Predicate<Entity> allowed = line.has("when") ? condition(line, "when") : _ -> true;
        return line.has("unless") ? allowed.and(condition(line, "unless").negate()) : allowed;
    }

    // A table of conditions that all have to hold, or a list of them, one of which has to
    public Predicate<Entity> condition(Table line, String key) {
        Predicate<Entity> any = null;
        for (var when : line.entries(key, null)) {
            Predicate<Entity> all = null;
            for (var name : when.keys()) {
                var type = conditions.get(name.contains(":") ? Identifier.fromString(name, "condition_type") : new Identifier(namespace, "condition_type", name));
                if (type == null) throw when.error(name, "isn't a condition." + TomlFile.suggest(name, conditions.getRegistryContents().keySet().stream().map(Identifier::name).toList()));
                var condition = type.read(when, name, this);
                all = all == null ? condition : all.and(condition);
            }
            if (all == null) throw line.error(key, "is empty. It needs at least one condition, like { remembers = \"my_mod:food\" }");
            any = any == null ? all : any.or(all);
        }
        if (any == null) throw line.missing(key, "is missing. It needs a condition, like " + key + " = { remembers = \"my_mod:food\" }");
        return any;
    }

    public MemoryType<?> memory(Table line, String key, String name) {
        return line.registered(key, name, "memory", memories);
    }

    // Those a key names, none without it
    public MemoryType<?>[] memories(Table line, String key) {
        return line.has(key) ? line.strings(key, null).stream().map(name -> memory(line, key, name)).toArray(MemoryType<?>[]::new) : new MemoryType<?>[0];
    }

    // One of a set of entities, such as those a sensor found. A null fallback makes the key required
    @SuppressWarnings("unchecked")
    public MemoryType<Set<Entity>> entities(Table line, String key, MemoryType<Set<Entity>> fallback) {
        if (!line.has(key) && fallback != null) return fallback;
        var name = line.string(key, null);
        var memory = memory(line, key, name);
        if (!memory.holdsEntities()) throw line.error(key, "is \"" + name + "\", which isn't a memory of entities." + TomlFile.suggest(name, memories.getRegistryContents().values().stream()
                .filter(MemoryType::holdsEntities).map(type -> type.getIdentifier().namespace() + ":" + type.getIdentifier().name()).toList()));
        return (MemoryType<Set<Entity>>) memory;
    }
}
