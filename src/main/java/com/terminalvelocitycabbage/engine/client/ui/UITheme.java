package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.Color;

/**
 * How {@link WidgetRenderNode}'s widgets look. A game restyles every widget at once by returning its own from
 * {@link WidgetRenderNode#theme()}, starting from {@link #dark(Identifier)} or from nothing.
 */
public record UITheme(
        Identifier font,
        int fontSize,
        int titleSize,
        Color panel, // the cards widgets sit on
        Color panelBorder,
        Color control, // fields, buttons and the tracks of toggles
        Color controlHover,
        Color controlSelected, // the chosen side of a toggle
        Color text,
        Color mutedText, // subtitles, hints, placeholders and unchosen options
        Color errorText,
        Color accent, // filled sliders, checked boxes, focused fields and primary buttons
        Color accentHover,
        Color sliderTrack,
        Color knob,
        int panelRadius,
        int controlRadius,
        int controlHeight,
        int padding, // inside panels
        int gap, // between rows and between the widgets in one
        int labelWidth // of the name column in property rows
) {

    /**
     * Dark gray rounded cards with blue accents, like the editors of Unreal Engine 5.
     * @param font The font every widget writes in.
     */
    public static UITheme dark(Identifier font) {
        return new UITheme(font, 15, 17,
                Color.ofHex("#141518"), Color.ofHex("#222327"),
                Color.ofHex("#2a2b2f"), Color.ofHex("#35363b"), Color.ofHex("#48494e"),
                Color.ofHex("#ececee"), Color.ofHex("#8f9096"), Color.ofHex("#ff7070"),
                Color.ofHex("#3d8ef7"), Color.ofHex("#5aa0fa"),
                Color.ofHex("#3a3b40"), Color.ofHex("#ffffff"),
                16, 9, 32, 16, 8, 150);
    }
}
