package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.event.Event;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The window's input to its UI, shared by every {@link UIRenderNode}: the events heard on the bus between frames, and the mouse.
 * It is snapshot once a frame, so each node reads the same input, and a node that doesn't run that frame (paused, say) misses
 * that input instead of hearing it later.
 */
public class UIInput {

    private final Set<Class<? extends Event>> registeredEvents = ConcurrentHashMap.newKeySet();
    private final List<Event> pending = new ArrayList<>(); // heard since the last snapshot, guarded by itself
    private final UIInputState frame = new UIInputState();
    private volatile boolean leftDown; // set from the input thread by UIClickController

    /**
     * Collects events of this class for the UI, from now on.
     */
    public void listenTo(Class<? extends Event> eventClass) {
        if (registeredEvents.add(eventClass)) {
            ClientBase.getInstance().getEventBus().subscribe(eventClass).handle(event -> {
                synchronized (pending) {
                    pending.add((Event) event);
                }
            });
        }
    }

    public void setLeftDown(boolean leftDown) {
        this.leftDown = leftDown;
    }

    /**
     * Window thread, before each frame is drawn: makes what was heard since the last frame this frame's input.
     */
    public void nextFrame() {
        frame.getEvents().clear();
        synchronized (pending) {
            frame.getEvents().addAll(pending);
            pending.clear();
        }
        var listener = ClientBase.getInstance().getInputCallbackListener();
        frame.getMousePosition().set((float) listener.getMouseX(), (float) listener.getMouseY());
        frame.setLeftDown(leftDown);
    }

    /**
     * @return This frame's input.
     */
    public UIInputState getState() {
        return frame;
    }
}
