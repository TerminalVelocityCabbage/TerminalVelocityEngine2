package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.renderer.shader.ShaderProgramConfig;
import com.terminalvelocitycabbage.engine.client.ui.data.ElementDeclaration;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.TextElementConfig;
import com.terminalvelocitycabbage.engine.state.State;
import com.terminalvelocitycabbage.engine.util.Color;
import com.terminalvelocitycabbage.templates.events.UICharInputEvent;
import com.terminalvelocitycabbage.templates.events.UIClickEvent;
import com.terminalvelocitycabbage.templates.events.UIScrollEvent;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.system.MemoryStack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.nanovg.NanoVG.*;

/**
 * A UI render node with ready-made widgets (panels, buttons, fields, sliders, toggles, checkboxes, dropdowns and collapsible
 * sections), all drawn in the style {@link #theme()} gives, so a game restyles every one at once. Subclasses declare their UI in
 * {@link #declareContent()}, and must listen for {@link UIClickEvent}, {@link UIScrollEvent} and {@link UICharInputEvent}.
 * Widgets keep their state between frames under the name they are given, which must be unique in the node.
 */
public abstract class WidgetRenderNode extends UIRenderNode {

    private static final int POPUP_ROW = 28, POPUP_GAP = 2; // the height of an open dropdown's options, and the space between them

    private UITheme styled; // the theme the configs below were made for
    private TextElementConfig text, muted, error, title, label, mutedLabel, accentLabel;

    // A dropdown's open list, drawn over everything after the content: the dropdown it hangs from (0 for none) and its options.
    // What is picked from it waits in picked, for picker to return the next frame
    private int popupAnchor, picker;
    private List<String> popupOptions = List.of();
    private String picked;
    private String highlighted; // the option a typed letter jumped to in the open list
    private boolean popupAnchored; // whether its dropdown was declared this frame

    private boolean typing, typingNow; // whether a field had focus or a dropdown was open last frame, and so far this frame

    public WidgetRenderNode(ShaderProgramConfig shaderProgramConfig) {
        super(shaderProgramConfig);
    }

    /**
     * @return How the widgets look, or null to draw nothing yet (while the font loads, say). Return the same instance each frame.
     */
    protected abstract UITheme theme();

    /**
     * Declares the UI, with the widgets below and the plain elements of {@link UIRenderNode}.
     */
    protected abstract void declareContent();

    @Override
    protected final void declareUI() {
        var theme = theme();
        if (theme == null) return;
        if (theme != styled) style(theme);
        typingNow = false;
        popupAnchored = false;
        declareContent();
        popup();
        typing = typingNow;
    }

    private void style(UITheme theme) {
        styled = theme;
        text = textConfig(theme.text(), theme.fontSize(), UI.TextWrapMode.WORDS);
        muted = textConfig(theme.mutedText(), theme.fontSize(), UI.TextWrapMode.WORDS);
        error = textConfig(theme.errorText(), theme.fontSize(), UI.TextWrapMode.WORDS);
        title = textConfig(theme.text(), theme.titleSize(), UI.TextWrapMode.NONE);
        label = textConfig(theme.text(), theme.fontSize(), UI.TextWrapMode.NONE);
        mutedLabel = textConfig(theme.mutedText(), theme.fontSize(), UI.TextWrapMode.NONE);
        accentLabel = textConfig(new Color(1f, 1f, 1f, 1f), theme.fontSize(), UI.TextWrapMode.NONE);
    }

    private TextElementConfig textConfig(Color color, int size, UI.TextWrapMode wrap) {
        return TextElementConfig.builder().fontIdentifier(styled.font()).fontSize(size).textColor(color).wrapMode(wrap).build();
    }

    /**
     * @return The theme widgets are drawn in this frame.
     */
    protected UITheme styled() {
        return styled;
    }

    /**
     * @return Whether a field had focus or a dropdown was open last frame, so a game can keep the letters typed into it from also
     * moving the player.
     */
    public boolean isTyping() {
        return typing;
    }

    // Layout props in the theme's measures
    private static String bg(Color color) {
        return "bg-[" + color.toPropString() + "]";
    }

    private static String px(int value) {
        return "[" + value + "px]";
    }

    private String controlBox() {
        return "h-" + px(styled.controlHeight()) + " rounded-" + px(styled.controlRadius()) + " align-y-[center]";
    }

    // Whether the element was clicked this frame
    protected boolean clicked(int id) {
        return heardEvent(id, UIClickEvent.EVENT) != null;
    }

    /**
     * A card that widgets sit on, its children top to bottom.
     * @param sizing Its size, such as "w-[360px] fit-y".
     */
    protected UIElement panel(String name, String sizing, Runnable children) {
        return container("panel_" + name, ElementDeclaration.of(sizing + " layout-[ttb] gap-" + px(styled.gap()) + " p-" + px(styled.padding())
                + " rounded-" + px(styled.panelRadius()) + " " + bg(styled.panel()) + " border-width-[1] border-color-[" + styled.panelBorder().toPropString() + "]"), children);
    }

    /**
     * A panel's title, with a dimmer subtitle on the right unless that is null.
     */
    protected void header(String title, String subtitle) {
        container("grow-x fit-y layout-[ltr] align-y-[center] pb-[4px]", () -> {
            container("grow-x fit-y", () -> text(title, this.title));
            if (subtitle != null) text(subtitle, mutedLabel);
        });
    }

    /**
     * Widgets side by side, centered on each other.
     */
    protected void row(Runnable children) {
        container("grow-x fit-y layout-[ltr] align-y-[center] gap-" + px(styled.gap()), children);
    }

    /**
     * A named value: the name in a column as wide as the theme's labelWidth, then the widgets that set it.
     */
    protected void property(String name, Runnable control) {
        row(() -> {
            // a long name wraps rather than pushing the widgets aside
            container("w-" + px(styled.labelWidth()) + " fit-y min-h-" + px(styled.controlHeight()) + " align-y-[center]", () -> text(name, text));
            container("grow-x fit-y layout-[ltr] align-y-[center] gap-" + px(styled.gap()), control);
        });
    }

    /**
     * Text on one line, as high as a widget so it lines up with the ones beside it.
     */
    protected void label(String text) {
        container("fit-x h-" + px(styled.controlHeight()) + " align-y-[center]", () -> text(text, label));
    }

    /**
     * Text that wraps to the width it is given.
     */
    protected void paragraph(String text) {
        text(text, this.text);
    }

    /**
     * Dimmer wrapping text, for hints and descriptions.
     */
    protected void hint(String text) {
        text(text, muted);
    }

    /**
     * Wrapping text in the theme's error color.
     */
    protected void errorText(String text) {
        text(text, error);
    }

    /**
     * An icon, size pixels square.
     */
    protected void icon(UIIcon icon, Color color, int size) {
        canvas(getUIContext().generateAutoId(), "w-" + px(size) + " h-" + px(size), (nvg, x, y, width, height) -> icon.paint(nvg, x, y, width, height, color));
    }

    /**
     * @return Whether it was clicked this frame.
     */
    protected boolean button(String name, String text) {
        return button(name, text, false);
    }

    /**
     * A button filled with the accent color, for the main action of a panel.
     * @return Whether it was clicked this frame.
     */
    protected boolean accentButton(String name, String text) {
        return button(name, text, true);
    }

    private boolean button(String name, String text, boolean accent) {
        int id = id("button_" + name);
        boolean hovered = isHovered(id);
        var color = accent ? (hovered ? styled.accentHover() : styled.accent()) : (hovered ? styled.controlHover() : styled.control());
        container(id, ElementDeclaration.of("fit-x px-[12px] align-x-[center] " + controlBox() + " " + bg(color)), () -> text(text, accent ? accentLabel : label));
        return clicked(id);
    }

    /**
     * A square button showing an icon.
     * @return Whether it was clicked this frame.
     */
    protected boolean iconButton(String name, UIIcon icon) {
        int id = id("icon_button_" + name);
        int size = styled.controlHeight();
        container(id, ElementDeclaration.of("w-" + px(size) + " align-x-[center] " + controlBox() + " " + bg(isHovered(id) ? styled.controlHover() : styled.control())),
                () -> icon(icon, styled.text(), size / 2));
        return clicked(id);
    }

    /**
     * Options side by side on one track, the selected one raised, as wide as there is room.
     * @return The index of the option clicked this frame, or else selected.
     */
    protected int segmented(String name, List<String> options, int selected) {
        int[] picked = {selected};
        container("grow-x p-[3px] gap-[3px] layout-[ltr] " + controlBox() + " " + bg(styled.control()), () -> {
            for (int i = 0; i < options.size(); i++) {
                int index = i, id = id("segment_" + name + "_" + i);
                boolean on = i == selected;
                String fill = on ? " " + bg(styled.controlSelected()) : isHovered(id) ? " " + bg(styled.controlHover()) : "";
                container(id, ElementDeclaration.of("grow align-x-[center] align-y-[center] rounded-" + px(Math.max(0, styled.controlRadius() - 3)) + fill),
                        () -> text(options.get(index), on ? label : mutedLabel));
                if (clicked(id)) picked[0] = index;
            }
        });
        return picked[0];
    }

    /**
     * An On and Off switch.
     * @return Its value after this frame's clicks.
     */
    protected boolean toggle(String name, boolean value) {
        return segmented(name, List.of("On", "Off"), value ? 0 : 1) == 0;
    }

    /**
     * @return Its value after this frame's clicks.
     */
    protected boolean checkbox(String name, boolean value) {
        int id = id("checkbox_" + name);
        boolean hovered = isHovered(id);
        var color = value ? (hovered ? styled.accentHover() : styled.accent()) : (hovered ? styled.controlHover() : styled.control());
        container(id, ElementDeclaration.of("w-[18px] h-[18px] rounded-[5px] align-x-[center] align-y-[center] " + bg(color)), () -> {
            if (value) icon(UIIcon.CHECK, new Color(1f, 1f, 1f, 1f), 14);
        });
        return clicked(id) != value;
    }

    /**
     * A track with a knob, filled up to it, as wide as there is room. Pressing anywhere on it grabs the knob until the button
     * is let go, wherever the pointer goes. A value outside min and max shows at the nearest end.
     * @param step What dragged values are rounded to a multiple of, or 0 for none.
     * @return Its value after this frame's dragging.
     */
    protected float slider(String name, float value, float min, float max, float step) {
        int id = id("slider_" + name);
        var dragging = useState(id + "_dragging", false);
        if (!getUIContext().getInputState().isLeftDown()) dragging.setValue(false);
        else if (clicked(id)) dragging.setValue(true);
        float fraction = max > min ? Math.clamp((value - min) / (max - min), 0f, 1f) : 0;
        var theme = styled;
        float knob = 7; // radius
        canvas(id, "grow-x h-" + px(theme.controlHeight()), (nvg, x, y, width, height) -> {
            float left = x + knob, right = x + width - knob, middle = y + height / 2, at = left + (right - left) * fraction;
            fillRect(nvg, left, middle - 2, right - left, 4, theme.sliderTrack());
            fillRect(nvg, left, middle - 2, at - left, 4, theme.accent());
            try (MemoryStack stack = MemoryStack.stackPush()) {
                nvgBeginPath(nvg);
                nvgCircle(nvg, at, middle, knob);
                nvgFillColor(nvg, color(stack, theme.knob()));
                nvgFill(nvg);
            }
        });
        if (!dragging.getValue() || max <= min) return value;
        var element = new UIElement(id, getUIContext());
        float at = Math.clamp((getUIContext().getInputState().getMousePosition().x - element.x() - knob) / Math.max(1, element.width() - 2 * knob), 0f, 1f);
        float dragged = min + (max - min) * at;
        return Math.clamp(step > 0 ? Math.round(dragged / step) * step : dragged, min, max);
    }

    // A rounded bar, for slider tracks
    private static void fillRect(long nvg, float x, float y, float width, float height, Color color) {
        if (width <= 0) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            nvgBeginPath(nvg);
            nvgRoundedRect(nvg, x, y, width, height, height / 2);
            nvgFillColor(nvg, color(stack, color));
            nvgFill(nvg);
        }
    }

    private static NVGColor color(MemoryStack stack, Color color) {
        return nvgRGBAf(color.r(), color.g(), color.b(), color.a(), NVGColor.malloc(stack));
    }

    /**
     * A one line text field. A click on it focuses it, and a click elsewhere or enter leaves it.
     * @param width Its width, such as "w-[90px]" or "grow-x".
     * @param placeholder Shown dimmed while it is empty and has no focus.
     * @return Its text, kept between frames, which starts as initial.
     */
    protected State<String> field(String name, String initial, String width, String placeholder) {
        int id = fieldId(name);
        var text = useState(id + "_text", initial);
        var focused = useState(id + "_focused", false);
        if (heardEvent(UIClickEvent.EVENT) != null) focused.setValue(clicked(id));
        var caret = useState(id + "_caret", Integer.MAX_VALUE); // how far into the text typing goes, past it meaning the end
        if (heardEvent(UIClickEvent.EVENT) != null) caret.setValue(Integer.MAX_VALUE);
        if (focused.getValue()) {
            for (var event : heardEvents(UICharInputEvent.EVENT)) {
                if (!(event instanceof UICharInputEvent input)) continue;
                String typed = text.getValue();
                int at = Math.min(caret.getValue(), typed.length());
                if (input.isEnter()) focused.setValue(false);
                else if (input.isLeft()) caret.setValue(Math.max(0, at - 1));
                else if (input.isRight()) caret.setValue(at + 1);
                else if (input.isHome()) caret.setValue(0);
                else if (input.isEnd()) caret.setValue(Integer.MAX_VALUE);
                else if (input.isDelete() && at < typed.length()) text.setValue(typed.substring(0, at) + typed.substring(at + 1));
                else if (input.isBackspace() && at > 0) {
                    text.setValue(typed.substring(0, at - 1) + typed.substring(at));
                    caret.setValue(at - 1);
                } else if (!input.isSpecialInput() && !Character.isISOControl(input.getCharacter())) {
                    text.setValue(typed.substring(0, at) + input.getCharacterString() + typed.substring(at));
                    caret.setValue(at + input.getCharacterString().length());
                }
            }
        }
        boolean focus = focused.getValue();
        typingNow |= focus;
        String outline = focus ? " border-width-[1] border-color-[" + styled.accent().toPropString() + "]" : "";
        container(id, ElementDeclaration.of(width + " px-[10px] layout-[ltr] clip-x " + controlBox() + " " + bg(isHovered(id) && !focus ? styled.controlHover() : styled.control()) + outline), () -> {
            if (text.getValue().isEmpty() && !focus) text(placeholder, mutedLabel);
            else if (!focus) text(text.getValue(), label);
            else {
                String typed = text.getValue();
                int at = Math.min(caret.getValue(), typed.length());
                if (at > 0) text(typed.substring(0, at), label);
                // the caret, blinking at the end. Within the text it stays, as blinking there would shift what follows it
                if (at < typed.length() || System.currentTimeMillis() % 1000 < 500) container("w-[2px] h-" + px(styled.fontSize()) + " ml-[1px] " + bg(styled.text()), null);
                if (at < typed.length()) text(typed.substring(at), label);
            }
        });
        return text;
    }

    // Field ids don't depend on where they are declared, so focus() reaches them from anywhere
    private int fieldId(String name) {
        return getUIContext().hashString("field_" + name, 0, 0);
    }

    /**
     * Gives a field focus, as if it was clicked, so it is ready to type in.
     */
    protected void focus(String name) {
        useState(fieldId(name) + "_focused", false).setValue(true);
    }

    /**
     * Gives a field focus with its text replaced, as when it opens for a new entry.
     */
    protected void focus(String name, String text) {
        focus(name);
        useState(fieldId(name) + "_text", text).setValue(text);
    }

    /**
     * @return Whether the field has focus.
     */
    protected boolean isFocused(String name) {
        return useState(fieldId(name) + "_focused", false).getValue();
    }

    /**
     * A number to type in a field, beside a slider that sets it too. While the field has no focus, it shows the value.
     * @return The value after this frame's typing and dragging: what is typed counts as soon as it is a number, even beyond the
     * slider's ends.
     */
    protected float numberSlider(String name, float value, float min, float max, float step) {
        var typed = field(name, format(value), "w-[84px]", "");
        float result = value;
        if (!isFocused(name)) typed.setValue(format(value));
        else {
            try {
                result = Float.parseFloat(typed.getValue());
            } catch (NumberFormatException e) {
                // not a number yet, like a lone minus sign
            }
        }
        float slid = slider(name, value, min, max, step);
        return slid != value ? slid : result;
    }

    /**
     * @return The number as short as it can be written: whole numbers without a decimal point, the rest to at most 4 places.
     */
    public static String format(float value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e9) return Long.toString((long) value);
        return new BigDecimal(value).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /**
     * A row that opens and closes what is under it, with a chevron pointing at it when open.
     * @param open Whether it shows as open, which the caller keeps.
     * @return Whether it was clicked this frame.
     */
    protected boolean disclosure(String name, String title, boolean open) {
        int id = id("disclosure_" + name);
        container(id, ElementDeclaration.of("grow-x px-[6px] gap-[8px] layout-[ltr] " + controlBox() + (isHovered(id) ? " " + bg(styled.controlHover()) : "")), () -> {
            icon(open ? UIIcon.CHEVRON_DOWN : UIIcon.CHEVRON_RIGHT, styled.mutedText(), 14);
            text(title, label);
        });
        return clicked(id);
    }

    /**
     * A disclosure that keeps whether it is open itself.
     * @return Whether it is open, after this frame's clicks.
     */
    protected boolean section(String name, String title, boolean initiallyOpen) {
        var open = useState(id("section_" + name) + "_open", initiallyOpen);
        if (disclosure(name, title, open.getValue())) open.setValue(!open.getValue());
        return open.getValue();
    }

    /**
     * A field showing current that opens a list of options under it when clicked, as wide as there is room.
     * @return The option picked from it, the frame after it was clicked, or null.
     */
    protected String dropdown(String name, String current, List<String> options) {
        int id = id("dropdown_" + name);
        boolean open = popupAnchor == id;
        container(id, ElementDeclaration.of("grow-x px-[10px] gap-[8px] layout-[ltr] " + controlBox() + " " + bg(isHovered(id) || open ? styled.controlHover() : styled.control())), () -> {
            container("grow-x fit-y clip-x", () -> text(current, label));
            icon(open ? UIIcon.CHEVRON_UP : UIIcon.CHEVRON_DOWN, styled.mutedText(), 14);
        });
        if (clicked(id)) popupAnchor = open ? 0 : id;
        // after the click, so the frame it opens in already counts it as open, or popup() would close it straight away
        if (popupAnchor == id) {
            popupAnchored = true;
            popupOptions = options;
        }
        if (picker != id || picked == null) return null;
        var choice = picked;
        picked = null;
        return choice;
    }

    // The open dropdown's options, floating under it over everything else. A click anywhere but on them or the dropdown closes it
    private void popup() {
        if (!popupAnchored) popupAnchor = 0; // its dropdown went away
        if (popupAnchor == 0) {
            highlighted = null;
            return;
        }
        int anchor = popupAnchor, list = getUIContext().hashString("widget_popup", 0, 0);
        if (heardEvent(UIClickEvent.EVENT) != null && !isHovered(list) && !isHovered(anchor)) {
            popupAnchor = 0;
            return;
        }
        typingNow = true; // letters typed jump through the list, so they mustn't also move the player
        jumpToTypedLetter(list);
        float width = new UIElement(anchor, getUIContext()).width();
        var props = "w-[" + width + "px] fit-y max-h-[280px] layout-[ttb] p-[4px] gap-[" + POPUP_GAP + "px] float-element-[" + anchor + "] attach-[top_left] to-[bottom_left] float-offset-y-[4] z-[100] "
                + "rounded-" + px(styled.controlRadius()) + " " + bg(styled.panel()) + " border-width-[1] border-color-[" + styled.controlHover().toPropString() + "]";
        scrollableContainer(list, ElementDeclaration.of(props), ElementDeclaration.of("w-[4px] rounded-[2px] " + bg(styled.mutedText())), () -> {
            for (var option : popupOptions) {
                int id = id("popup_option_" + option);
                boolean lit = isHovered(id) || option.equals(highlighted);
                container(id, ElementDeclaration.of("grow-x h-[" + POPUP_ROW + "px] px-[8px] align-y-[center] rounded-[6px]" + (lit ? " " + bg(styled.controlHover()) : "")), () -> text(option, label));
                if (!clicked(id)) continue;
                picker = anchor;
                picked = option;
                popupAnchor = 0;
            }
        });
    }

    // A letter typed jumps to the first option whose name starts with it (after any "namespace:", as most options share theirs),
    // which lights up and scrolls to the top of the list
    private void jumpToTypedLetter(int list) {
        for (var event : heardEvents(UICharInputEvent.EVENT)) {
            if (!(event instanceof UICharInputEvent typed) || typed.isSpecialInput()) continue;
            var letter = typed.getCharacterString().toLowerCase(Locale.ROOT);
            for (int index = 0; index < popupOptions.size(); index++) {
                var option = popupOptions.get(index);
                if (!option.substring(option.lastIndexOf(':') + 1).toLowerCase(Locale.ROOT).startsWith(letter)) continue;
                highlighted = option;
                // the share of the list's scrollable range above the option, which is how scrollableContainer keeps its place
                float range = popupOptions.size() * (POPUP_ROW + POPUP_GAP) - POPUP_GAP - new UIElement(list, getUIContext()).height();
                if (range > 0) useState(list + "_scroll_pct", 0f).setValue(Math.min(1f, index * (POPUP_ROW + POPUP_GAP) / range));
                break;
            }
        }
    }

    /**
     * Rows that scroll when there are more than fit, with a thin scrollbar.
     * @param props The list's size and layout, such as "grow-x fit-y max-h-[300px] layout-[ttb] gap-[4px] pr-[10px]".
     */
    protected UIElement scrollList(String name, String props, Runnable rows) {
        return scrollableContainer(id("scroll_" + name), ElementDeclaration.of(props), ElementDeclaration.of("w-[4px] rounded-[2px] " + bg(styled.mutedText())), rows);
    }
}
