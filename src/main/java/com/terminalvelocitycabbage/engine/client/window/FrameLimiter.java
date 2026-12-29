package com.terminalvelocitycabbage.engine.client.window;

import java.util.concurrent.locks.LockSupport;

/**
 * Holds a render loop back to a frame rate. Used by one thread
 */
class FrameLimiter {

    private static final long SPIN_NANOS = 2_000_000; //sleeps can end this late, so the last of each wait is spun

    private long next; //System.nanoTime() the next frame may start at

    /**
     * Waits until the next frame is due
     * @param framesPerSecond the most frames per second, or 0 for no limit
     */
    void await(int framesPerSecond) {
        long now = System.nanoTime();
        if (framesPerSecond <= 0) {
            next = now;
            return;
        }
        //from when this one was due, so late wake-ups don't add up, but without rushing to make up for a slow frame
        next = Math.max(now, next + 1_000_000_000L / framesPerSecond);
        for (long left = next - now; left > 0; left = next - System.nanoTime()) {
            if (left > SPIN_NANOS) LockSupport.parkNanos(left - SPIN_NANOS);
            else Thread.onSpinWait();
        }
    }
}
