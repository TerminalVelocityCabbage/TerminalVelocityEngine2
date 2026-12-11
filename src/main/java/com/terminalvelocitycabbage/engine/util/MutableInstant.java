package com.terminalvelocitycabbage.engine.util;

/**
 * A utility class to track and update a set instant in time, useful for calculating deltaTime and storing it for
 * later use.
 */
public class MutableInstant {

    long instant;
    long nanoInstant; //System.nanoTime() at the stored instant, for sub-millisecond deltas

    private MutableInstant(long instant) {
        this.instant = instant;
        this.nanoInstant = System.nanoTime();
    }

    /**
     * @return a new instance of {@link MutableInstant} with the current time
     */
    public static MutableInstant ofNow() {
        return new MutableInstant(System.currentTimeMillis());
    }

    /**
     * @return The currently stored instant in time
     */
    public long getTimeInMillis() {
        return instant;
    }

    /**
     * Updates the stored instant to the current time.
     */
    public void now() {
        this.instant = System.currentTimeMillis();
        this.nanoInstant = System.nanoTime();
    }

    /**
     * @return The deltaTime between now and the stored instant
     */
    public long getDeltaTime() {
        return System.currentTimeMillis() - instant;
    }

    /**
     * @return The deltaTime between now and the stored instant in milliseconds, with sub-millisecond precision
     */
    public float getPreciseDeltaTime() {
        return (System.nanoTime() - nanoInstant) / 1_000_000f;
    }

}
