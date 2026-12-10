package com.terminalvelocitycabbage.engine.client.input.controller;

import com.terminalvelocitycabbage.engine.client.input.control.Control;
import com.terminalvelocitycabbage.engine.client.input.types.ButtonAction;

import java.time.Duration;

/**
 * A {@link BooleanController} that calls {@link #onPress()} once when its controls are pressed, then again at most once
 * per delay while they stay held. {@link ButtonAction#PRESSED} alone reports true on every input update while held.
 */
public abstract class DelayedPressController extends BooleanController {

    private final long delayNanos;
    private boolean held;
    private long nextPress; //System.nanoTime() at which a held press may fire again

    /**
     * @param delay The time between repeated presses while held
     * @param controls The {@link Control}s that press this controller
     */
    public DelayedPressController(Duration delay, Control... controls) {
        super(ButtonAction.PRESSED, false, controls);
        this.delayNanos = delay.toNanos();
    }

    @Override
    public final void act() {
        if (!isEnabled()) {
            held = false;
            return;
        }
        long now = System.nanoTime();
        //A new press always fires; a held one waits out the delay
        if (held && now - nextPress < 0) return;
        held = true;
        nextPress = now + delayNanos;
        onPress();
    }

    /**
     * Called on a new press, and once per delay while held
     */
    public abstract void onPress();
}
