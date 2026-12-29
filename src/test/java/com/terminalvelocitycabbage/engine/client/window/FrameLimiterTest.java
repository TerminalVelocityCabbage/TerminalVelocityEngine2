package com.terminalvelocitycabbage.engine.client.window;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrameLimiterTest {

    private static double secondsFor(FrameLimiter limiter, int frames, int limit) {
        long start = System.nanoTime();
        for (int i = 0; i < frames; i++) limiter.await(limit);
        return (System.nanoTime() - start) / 1e9;
    }

    @Test
    void holdsFramesToTheLimit() {
        var limiter = new FrameLimiter();
        limiter.await(0);
        assertEquals(0.5, secondsFor(limiter, 30, 60), 0.1);
    }

    @Test
    void doesNotWaitWithoutALimit() {
        assertTrue(secondsFor(new FrameLimiter(), 1000, 0) < 0.1);
    }

    @Test
    void doesNotRushAfterASlowFrame() throws InterruptedException {
        var limiter = new FrameLimiter();
        limiter.await(50);
        Thread.sleep(200);
        limiter.await(50); //late, so at once
        assertTrue(secondsFor(limiter, 5, 50) > 0.09);
    }
}
