package com.terminalvelocitycabbage.engine.client.ui;

import java.util.Map;

/**
 * The text selected in the UI: dragged out across any of the selectable text elements ({@link UIRenderNode#selectableText}),
 * which are ordered as they were declared. There is one selection per {@link UIContext}.
 */
public final class UISelection {

    /** A place in the text: the character index (0 to the text's length) in the text element with this id */
    public record Point(int elementId, int index) {
    }

    private volatile Point anchor, focus; // where the drag began, and where it is now
    private volatile boolean dragging;
    private volatile String text = "";
    private Map<Integer, Integer> order = Map.of(); // element id to its place in declaration order, from the last frame

    public void clear() {
        anchor = null;
        focus = null;
        dragging = false;
        text = "";
    }

    // The selected text, with a new line between the text elements it spans
    public String getText() {
        return text;
    }

    void setText(String text) {
        this.text = text;
    }

    void setOrder(Map<Integer, Integer> order) {
        this.order = order;
    }

    boolean isDragging() {
        return dragging;
    }

    void stopDragging() {
        dragging = false;
    }

    // A press starts a new selection at the point, or clears it when nothing selectable was pressed
    void start(Point point) {
        anchor = point;
        focus = point;
        dragging = point != null;
        if (point == null) text = "";
    }

    // Dragging moves the end that isn't the anchor
    void dragTo(Point point) {
        focus = point;
    }

    // The characters [from, to) of the text element's text that are selected, or null when none are
    int[] rangeIn(int elementId, int length) {
        var a = anchor;
        var f = focus;
        if (a == null || f == null || !order.containsKey(a.elementId()) || !order.containsKey(f.elementId()) || !order.containsKey(elementId)) return null;
        // the earlier end is the start, whichever way the drag went
        boolean forward = order.get(a.elementId()) < order.get(f.elementId()) || (a.elementId() == f.elementId() && a.index() <= f.index());
        var start = forward ? a : f;
        var end = forward ? f : a;
        int place = order.get(elementId), startPlace = order.get(start.elementId()), endPlace = order.get(end.elementId());
        if (place < startPlace || place > endPlace) return null;
        int from = place == startPlace ? start.index() : 0;
        int to = place == endPlace ? end.index() : length;
        return from < to ? new int[]{Math.min(from, length), Math.min(to, length)} : null;
    }
}
