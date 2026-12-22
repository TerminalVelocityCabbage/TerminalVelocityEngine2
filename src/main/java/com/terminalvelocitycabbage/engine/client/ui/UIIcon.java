package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.util.Color;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.system.MemoryStack;

import static org.lwjgl.nanovg.NanoVG.*;

/**
 * Small line icons drawn with NanoVG, so they stay sharp at any size and take any color. Declared with
 * {@link WidgetRenderNode#icon(UIIcon, Color, int)}.
 */
public enum UIIcon {
    CHEVRON_RIGHT,
    CHEVRON_DOWN,
    CHEVRON_UP,
    PLUS,
    MINUS,
    CLOSE,
    CHECK,
    MORE;

    // Strokes (or, for the dots of MORE, fills) the icon centered in the box, scaled to its shorter side
    public void paint(long nvg, float x, float y, float width, float height, Color color) {
        float r = Math.min(width, height) / 2, cx = x + width / 2, cy = y + height / 2;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGColor nvgColor = NVGColor.malloc(stack);
            nvgRGBAf(color.r(), color.g(), color.b(), color.a(), nvgColor);
            nvgStrokeColor(nvg, nvgColor);
            nvgFillColor(nvg, nvgColor);
            nvgStrokeWidth(nvg, Math.max(1.5f, r / 4));
            nvgLineCap(nvg, NVG_ROUND);
            nvgLineJoin(nvg, NVG_ROUND);
            nvgBeginPath(nvg);
            switch (this) {
                case CHEVRON_RIGHT -> polyline(nvg, cx - r * 0.25f, cy - r * 0.5f, cx + r * 0.25f, cy, cx - r * 0.25f, cy + r * 0.5f);
                case CHEVRON_DOWN -> polyline(nvg, cx - r * 0.5f, cy - r * 0.25f, cx, cy + r * 0.25f, cx + r * 0.5f, cy - r * 0.25f);
                case CHEVRON_UP -> polyline(nvg, cx - r * 0.5f, cy + r * 0.25f, cx, cy - r * 0.25f, cx + r * 0.5f, cy + r * 0.25f);
                case PLUS -> {
                    polyline(nvg, cx - r * 0.6f, cy, cx + r * 0.6f, cy);
                    polyline(nvg, cx, cy - r * 0.6f, cx, cy + r * 0.6f);
                }
                case MINUS -> polyline(nvg, cx - r * 0.6f, cy, cx + r * 0.6f, cy);
                case CLOSE -> {
                    polyline(nvg, cx - r * 0.45f, cy - r * 0.45f, cx + r * 0.45f, cy + r * 0.45f);
                    polyline(nvg, cx - r * 0.45f, cy + r * 0.45f, cx + r * 0.45f, cy - r * 0.45f);
                }
                case CHECK -> polyline(nvg, cx - r * 0.55f, cy, cx - r * 0.15f, cy + r * 0.4f, cx + r * 0.55f, cy - r * 0.4f);
                case MORE -> {
                    for (int i = -1; i <= 1; i++) nvgCircle(nvg, cx + i * r * 0.6f, cy, r * 0.17f);
                }
            }
            if (this == MORE) nvgFill(nvg);
            else nvgStroke(nvg);
        }
    }

    // Adds a line through the points, given as x and y pairs, to the current path
    private static void polyline(long nvg, float... points) {
        nvgMoveTo(nvg, points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) nvgLineTo(nvg, points[i], points[i + 1]);
    }
}
