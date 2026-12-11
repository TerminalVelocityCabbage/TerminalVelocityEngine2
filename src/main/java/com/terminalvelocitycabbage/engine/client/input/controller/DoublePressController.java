package com.terminalvelocitycabbage.engine.client.input.controller;

import com.terminalvelocitycabbage.engine.client.input.control.Control;
import com.terminalvelocitycabbage.engine.client.input.types.ButtonAction;

import java.time.Duration;

/**
 * A {@link BooleanController} that calls {@link #onDoublePress()} when its controls are pressed twice within a window,
 * like double tapping a key. Holding a press doesn't count again, and a third press starts a new pair.
 */
public abstract class DoublePressController extends BooleanController {

    private final long windowNanos;
    private boolean held;
    private boolean waiting; //Whether a first press is waiting for its second
    private long firstPress; //System.nanoTime() of the waiting first press

    /**
     * @param window The longest time between the two presses
     * @param controls The {@link Control}s that press this controller
     */
    public DoublePressController(Duration window, Control... controls) {
        super(ButtonAction.PRESSED, false, controls);
        this.windowNanos = window.toNanos();
    }

    @Override
    public final void act() {
        if (!isEnabled()) {
            held = false;
            return;
        }
        //PRESSED reports true on every input update while held, only the first one is a new press
        if (held) return;
        held = true;
        long now = System.nanoTime();
        if (waiting && now - firstPress <= windowNanos) {
            waiting = false;
            onDoublePress();
        } else {
            waiting = true;
            firstPress = now;
        }
    }

    /**
     * Called on the second of two presses within the window
     */
    public abstract void onDoublePress();
}
