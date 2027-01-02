package com.terminalvelocitycabbage.engine.content;

import java.util.Random;

// Two numbers of a content file, written as [min, max], or as one for both
public record Range(float min, float max) {

    // Anywhere in it, at random
    public float pick(Random random) {
        return min + (max - min) * random.nextFloat();
    }
}
