package com.terminalvelocitycabbage.engine.ai;

import com.terminalvelocitycabbage.engine.ecs.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

// One thing an entity does, started by its brain once its memory requirements and start conditions hold. A behavior should do
// one thing, read what it needs from memories (sensors gather it) and keep its options in fields with fluent setters. B is the
// subclass itself, so the setters every behavior shares return it and chain with the subclass's own. Each entity's brain is
// built fresh, so fields may also hold that entity's state.
//
// Lifecycle: start once, then each tick shouldKeepRunning decides between tick and stop. The default shouldKeepRunning is false,
// so a behavior that doesn't override it does its work in start and stops the same tick
public abstract class Behavior<B extends Behavior<B>> {

    private final List<MemoryType<?>> required = new ArrayList<>(), forbidden = new ArrayList<>();
    private Predicate<Entity> startCondition = entity -> true;
    private Predicate<Entity> stopCondition = entity -> false;
    private Consumer<Entity> onStart = entity -> {}, onStop = entity -> {};
    private ToIntFunction<Entity> runtime = entity -> 60;
    private ToIntFunction<Entity> cooldown = entity -> 0;
    private boolean running;
    private long endTick, cooldownEndTick; // brain ticks at which the current run times out, and after which it may start again

    @SuppressWarnings("unchecked")
    protected final B self() {
        return (B) this;
    }

    // For subclass constructors: memories that must hold a value for this behavior to start
    protected final void requires(MemoryType<?>... memories) {
        required.addAll(List.of(memories));
    }

    // For subclass constructors: memories that must be empty for this behavior to start
    protected final void requiresAbsent(MemoryType<?>... memories) {
        forbidden.addAll(List.of(memories));
    }

    // Longest a run lasts, in ticks (60 by default); it may stop sooner through shouldKeepRunning or stopIf
    public final B runFor(int ticks) {
        return runFor(entity -> ticks);
    }

    // A run lasts a random number of ticks between min and max, inclusive, picked each time it starts
    public final B runFor(int minTicks, int maxTicks) {
        return runFor(entity -> ThreadLocalRandom.current().nextInt(minTicks, maxTicks + 1));
    }

    public final B runFor(ToIntFunction<Entity> ticks) {
        runtime = ticks;
        return self();
    }

    // Runs until shouldKeepRunning or stopIf ends it
    public final B noTimeout() {
        return runFor(Integer.MAX_VALUE);
    }

    // Ticks after a run before it may start again
    public final B cooldownFor(int ticks) {
        return cooldownFor(entity -> ticks);
    }

    public final B cooldownFor(int minTicks, int maxTicks) {
        return cooldownFor(entity -> ThreadLocalRandom.current().nextInt(minTicks, maxTicks + 1));
    }

    public final B cooldownFor(ToIntFunction<Entity> ticks) {
        cooldown = ticks;
        return self();
    }

    // An extra condition to start, checked after the memory requirements
    public final B startCondition(Predicate<Entity> condition) {
        startCondition = condition;
        return self();
    }

    // Stops a run as soon as condition holds
    public final B stopIf(Predicate<Entity> condition) {
        stopCondition = condition;
        return self();
    }

    // Runs right before start
    public final B whenStarting(Consumer<Entity> callback) {
        onStart = callback;
        return self();
    }

    // Runs right before stop, whatever ended the run
    public final B whenStopping(Consumer<Entity> callback) {
        onStop = callback;
        return self();
    }

    // Checks beyond the memory requirements, which already hold here
    protected boolean canStart(Entity entity, Brain brain) {
        return true;
    }

    protected void start(Entity entity, Brain brain) {
    }

    // Whether a run continues this tick. Memory requirements are not checked again, so check any this depends on
    protected boolean shouldKeepRunning(Entity entity, Brain brain) {
        return false;
    }

    protected void tick(Entity entity, Brain brain) {
    }

    // Must leave the behavior ready to start again, whether the run finished, timed out or was cut short
    protected void stop(Entity entity, Brain brain) {
    }

    // Brain and group behaviors only: starts a run if every condition holds
    public final boolean tryStart(Entity entity, Brain brain) {
        if (running || brain.getTicks() < cooldownEndTick) return false;
        for (var memory : required) if (!brain.hasMemory(memory)) return false;
        for (var memory : forbidden) if (brain.hasMemory(memory)) return false;
        if (!startCondition.test(entity) || !canStart(entity, brain)) return false;
        running = true;
        endTick = brain.getTicks() + runtime.applyAsInt(entity);
        onStart.accept(entity);
        start(entity, brain);
        return true;
    }

    // Brain and group behaviors only: ticks a running behavior, or stops it once it timed out or shouldn't keep running
    public final void tickOrStop(Entity entity, Brain brain) {
        if (brain.getTicks() < endTick && shouldKeepRunning(entity, brain) && !stopCondition.test(entity)) tick(entity, brain);
        else doStop(entity, brain);
    }

    // Brain and group behaviors only: ends the run and starts the cooldown
    public final void doStop(Entity entity, Brain brain) {
        running = false;
        cooldownEndTick = brain.getTicks() + cooldown.applyAsInt(entity);
        onStop.accept(entity);
        stop(entity, brain);
    }

    public final boolean isRunning() {
        return running;
    }

    // How debug views show this behavior; groups add what they are running
    public String describe() {
        return getClass().getSimpleName();
    }
}
