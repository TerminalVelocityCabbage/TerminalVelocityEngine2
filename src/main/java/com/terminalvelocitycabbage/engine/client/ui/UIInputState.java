package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.event.Event;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

public class UIInputState {

    private final Vector2f mousePosition = new Vector2f();
    private final List<Event> events = new ArrayList<>();
    private boolean leftDown;

    public UIInputState() {
    }

    public void copyFrom(UIInputState other) {
        synchronized (other) {
            this.mousePosition.set(other.mousePosition);
            this.leftDown = other.leftDown;
            this.events.clear();
            this.events.addAll(other.events);
        }
    }

    public void resetOneTimeState() {
        events.clear();
    }

    // Whether the left mouse button is held this frame, for dragging
    public boolean isLeftDown() {
        return leftDown;
    }

    public void setLeftDown(boolean leftDown) {
        this.leftDown = leftDown;
    }

    public Vector2f getMousePosition() {
        return mousePosition;
    }

    public List<Event> getEvents() {
        return events;
    }
}
