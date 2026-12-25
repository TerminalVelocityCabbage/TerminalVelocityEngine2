package com.terminalvelocitycabbage.engine.pools;

/**
 * An interface that defines an object which can be pooled
 */
public interface Poolable {
    //Resets every value of this object to its default, as whoever gets it next has to find it like a new one. Runs when it is created
    //and each time it is freed
    void setDefaults();

    //Gives back anything held outside the heap (a sound source, say), once each time it is freed, before setDefaults
    default void cleanup() {}
}