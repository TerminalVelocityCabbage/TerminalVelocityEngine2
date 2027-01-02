package com.terminalvelocitycabbage.engine.util;

import java.util.Random;

// A Random for one thread: the same numbers as java.util.Random from the same seed, without the atomic update it pays on every roll
public class UnsharedRandom extends Random {

    private static final long MULTIPLIER = 0x5DEECE66DL, ADDEND = 0xBL, MASK = (1L << 48) - 1;

    private long seed; // no initializer: Random's constructor sets it through setSeed before this class's fields would be

    public UnsharedRandom(long seed) {
        super(seed);
    }

    @Override
    public void setSeed(long seed) {
        super.setSeed(seed); // also clears Random's cached gaussian
        this.seed = (seed ^ MULTIPLIER) & MASK;
    }

    // Random's linear congruential step, which every other roll is built from
    @Override
    protected int next(int bits) {
        seed = (seed * MULTIPLIER + ADDEND) & MASK;
        return (int) (seed >>> (48 - bits));
    }
}
