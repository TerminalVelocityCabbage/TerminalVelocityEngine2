package com.terminalvelocitycabbage.engine.ai;

import com.terminalvelocitycabbage.engine.ecs.Entity;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;

// Gathers one kind of information for a brain every scanRate ticks and writes it into memories, for behaviors to act on. A sensor
// should only set and clear memories, never act on the entity. S is the subclass itself, so the setters every sensor shares
// return it and chain with the subclass's own. Each entity's brain is built fresh, so fields may also hold that entity's state
public abstract class Sensor<S extends Sensor<S>> {

    private final List<MemoryType<?>> memories;
    private int scanRate = 20;
    private Predicate<Entity> scanCondition = entity -> true;
    private Consumer<Entity> afterScan = entity -> {};
    // brain tick of the next scan; the first comes at a random offset, so brains built together don't all scan on one tick
    private long nextScan = -1;

    // memories: those this sensor writes, which debug views list with it
    protected Sensor(MemoryType<?>... memories) {
        this.memories = List.of(memories);
    }

    @SuppressWarnings("unchecked")
    protected final S self() {
        return (S) this;
    }

    // Ticks between scans, 20 by default
    public final S scanRate(int ticks) {
        scanRate = ticks;
        return self();
    }

    // Skips a scan (until the next one is due) while condition fails
    public final S onlyScanIf(Predicate<Entity> condition) {
        scanCondition = condition;
        return self();
    }

    // Runs after each scan
    public final S afterScanning(Consumer<Entity> callback) {
        afterScan = callback;
        return self();
    }

    protected abstract void scan(Entity entity, Brain brain);

    // Brain only: scans when one is due
    public final void tick(Entity entity, Brain brain) {
        if (nextScan < 0) nextScan = brain.getTicks() + ThreadLocalRandom.current().nextInt(Math.max(1, scanRate));
        if (brain.getTicks() < nextScan) return;
        nextScan = brain.getTicks() + scanRate;
        if (!scanCondition.test(entity)) return;
        scan(entity, brain);
        afterScan.accept(entity);
    }

    public final List<MemoryType<?>> getMemories() {
        return memories;
    }

    // The brain tick of the next scan
    public final long getNextScan() {
        return nextScan;
    }

    // How debug views show this sensor
    public String describe() {
        return getClass().getSimpleName();
    }
}
