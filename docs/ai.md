# Terminal Velocity Engine 2 Entity AI

Entities think with a `Brain` (`engine.ai`), modeled on SmartBrainLib. Sensors scan the world and write memories, and behaviors
read those memories to decide what to do. Behaviors are grouped into activities, and one activity runs at a time.

## Pieces

- `MemoryType<T>`: a typed key, such as `MemoryType.of("mymod", "walk_target")`. A brain holds at most one value for each type,
  optionally with a lifetime in ticks. Register each one with `MemoryTypeRegistrationEvent.registerMemoryType`.
  - `MemoryType.entities("mymod", "targets")` makes a memory of a set of entities. It is kept as an ECS relationship from the
    remembering entity, so a freed entity drops out of every memory by itself, and
    `manager.getAllEntitiesThat(type.relationship(), entity)` finds every entity that remembers it.
  - A brain learns its entity on its first tick, so it can only remember entities after that.
- `Sensor<S>`: scans every `scanRate` ticks (20 by default) and writes the memories it declares in its constructor.
  - Optional settings: `onlyScanIf(predicate)` and `afterScanning(callback)`.
  - `NearbyEntitiesSensor` is a ready-made one: `.with(SomeComponent.class)`, `.radius(r)` and `.matching(predicate)`. It searches through `Manager.forEachWithin`, which checks every positioned entity until a `SpatialIndexSystem` (or `Manager.updateSpatialIndex`) runs, then only the grid cells around the entity; run that system in a routine step before the brains.
- `Behavior<B>`: something the entity does.
  - A subclass declares its needs in its constructor with `requires(...)` and `requiresAbsent(...)`, then overrides the hooks
    `canStart`, `start`, `shouldKeepRunning`, `tick` and `stop`.
  - A behavior stops in the same tick it started unless `shouldKeepRunning` says otherwise.
  - Every behavior also takes these fluent settings:
    - `runFor(ticks)`, `runFor(min, max)` or `noTimeout()`
    - `cooldownFor(...)`
    - `startCondition(predicate)` and `stopIf(predicate)`
    - `whenStarting(callback)` and `whenStopping(callback)`
- Groups (`templates.ai.behaviors`) are behaviors made of other behaviors:
  - `FirstApplicable` runs the first child that can start.
  - `OneRandom` runs a random child that can start.
  - `Sequential` runs its children in order.
  - `AllApplicable` runs every child that can start.
  - The package also has `Idle` (does nothing for its runtime) and `CustomBehavior` (runs a callback when it starts).
- `Activity`: a named set of behaviors.
  - The core activity always runs. Idle runs when no other activity can.
  - Other activities are added with `ActivityGroup.of(activity, behaviors...)`, plus `requires(memories...)` and
    `clearsWhenStopped(memories...)`.

## Each tick

`Brain.tick(entity)` runs these steps in order:

1. Forget expired memories.
2. Tick the sensors.
3. Start any behaviors of the core and current activities that can start.
4. Tick the running behaviors, and stop those that are done.
5. Switch to the first activity whose required memories are all present, or else to idle. The switch stops the old activity's
   behaviors and clears the memories it lists.

## ECS

Give an entity a `BrainComponent` holding its brain, then run `BrainSystem` in a routine. Build a new brain for each entity,
because behaviors and sensors keep that entity's state in their fields:

```java
Supplier<Brain> rabbit = () -> Brain.builder()
        .sensors(new NearbyPlayersSensor().radius(12))
        .core(new MoveToWalkTarget())
        .idle(new AvoidEntity().within(5).safeAt(10),
              new OneRandom(new SetRandomWalkTarget().radius(8), new Idle().runFor(40, 100)))
        .build();
```

`Brain.debugInfo()` summarizes a brain for debugging: its activity, each sensor and when it next scans, each memory with its time
left, and the running behaviors.

## Brains from files

A `BrainReader` (`templates.ai`) makes brains from TOML, so that they can be put together without Java:

```toml
sensors = [{ type = "mymod:nearby_players", radius = 12 }]
core = "mymod:walk"
idle = [
    { type = "mymod:flee", when = { hungry = false } },
    { type = "mymod:rest", ticks = [40, 100], cooldown = 200 },
]

[[activity]]
name = "mymod:eat"
needs = "mymod:food"
behaviors = "mymod:eat"
```

The engine has no types of its own to name in files. A game registers those it wants, the engine's ready-made behaviors too, under its
own namespace, in `BehaviorTypeRegistrationEvent`, `SensorTypeRegistrationEvent` and `ConditionTypeRegistrationEvent`. Each reads its
own settings, and gets the reader for the memories, conditions and other behaviors they name:

```java
event.register(new Identifier("mymod", "behavior_type", "rest"), (line, brains) -> new Idle());
event.register(new Identifier("mymod", "behavior_type", "first"), (line, brains) -> new FirstApplicable(brains.behaviors(line, "of")));
```

The game publishes these events with registers of its own, then reads a new brain for each entity:

```java
var reader = new BrainReader("mymod", sensorTypes, behaviorTypes, conditionTypes, memoryTypes);
Supplier<Brain> rabbit = () -> reader.read(new Table(config, "at the top"));
```

- Every behavior also takes `ticks`, `cooldown` (a number, or `[min, max]`), `when`, `unless` and `clears` (memories it forgets when it stops).
- All conditions in `when` have to hold. In a list of tables, those of any one table do. A condition of the reader's namespace is named without it.
