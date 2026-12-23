package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.event.Event;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

public class UIInputState {

    private final Vector2f mousePosition = new Vector2f();
    private final List<Event> events;
    private boolean leftDown;

    public UIInputState() {
        this(new ArrayList<>());
    }

    private UIInputState(List<Event> events) {
        this.events = events;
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

    // The same input with the mouse in units of scale pixels
    UIInputState scaled(float scale) {
        var scaled = new UIInputState(events);
        scaled.mousePosition.set(mousePosition).div(scale);
        scaled.leftDown = leftDown;
        return scaled;
    }

    public List<Event> getEvents() {
        return events;
    }
}
