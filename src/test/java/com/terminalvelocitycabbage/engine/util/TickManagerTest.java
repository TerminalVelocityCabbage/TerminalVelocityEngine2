package com.terminalvelocitycabbage.engine.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TickManagerTest {

    private static final long SECOND = 1_000_000_000;

    private static int ticksAfter(TickManager manager, long now) {
        manager.advance(now);
        int ticks = 0;
        while (manager.hasTick()) ticks++;
        return ticks;
    }

    @Test
    void ticksAtItsRate() {
        var manager = new TickManager(20);
        long now = System.nanoTime() + SECOND;
        ticksAfter(manager, now);
        int ticks = 0;
        for (int i = 1; i <= 100; i++) ticks += ticksAfter(manager, now + i * SECOND / 10);
        assertEquals(200, ticks, 1);
    }

    //a short counter overflowed after a longer pause, and stopped the program ticking for as long again
    @Test
    void skipsWhatItMissedWhileSuspended() {
        var manager = new TickManager(20);
        long now = System.nanoTime() + SECOND;
        ticksAfter(manager, now);
        assertEquals(20, ticksAfter(manager, now + 3600 * SECOND), 1);
        assertEquals(2, ticksAfter(manager, now + 3600 * SECOND + SECOND / 10), 1);
    }
}
