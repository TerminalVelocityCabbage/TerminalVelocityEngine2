package com.terminalvelocitycabbage.engine.util;

/**
 * A utility class which makes managing whether a tick is needed or not
 */
public class TickManager {

    //The most time to catch up on: a program that was suspended (a computer that slept) skips the rest instead of running it all at once
    private static final double MAX_BEHIND_NANOS = 1_000_000_000;

    private final double nanosPerTick;
    private double compoundTime;
    private int ticks;
    private long lastUpdateTime;

    public TickManager(float ticksPerSecond) {
        this.nanosPerTick = 1000000000d / ticksPerSecond; //1000000000 nanoseconds in a second
        this.compoundTime = 0;
        this.lastUpdateTime = System.nanoTime();
    }

    /**
     * adjusts the compound time of this tick manager based on the time since the last tick
     */
    public void update() {
        advance(System.nanoTime());
    }

    /**
     * {@link #update()} at a given time, for tests
     */
    void advance(long now) {
        this.compoundTime = Math.min(this.compoundTime + (now - lastUpdateTime), Math.max(MAX_BEHIND_NANOS, this.nanosPerTick));
        lastUpdateTime = now;
        while (this.compoundTime >= this.nanosPerTick) {
            this.ticks++;
            this.compoundTime -= this.nanosPerTick;
        }
    }

    /**
     * @return a boolean to represent whether this tick manager has a tick
     */
    public boolean hasTick() {
        if (this.ticks < 1) {
            return false;
        }
        this.ticks--;
        return true;
    }
}
