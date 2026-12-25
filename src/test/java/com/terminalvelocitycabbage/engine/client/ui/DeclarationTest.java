package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.ui.data.*;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.LayoutConfig;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.TextElementConfig;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.Color;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class DeclarationTest {

    //Parsed declarations are cached by the context of the frame being declared
    @BeforeEach
    void setUp() {
        new UIContext().beginFrame(400, 300, 1);
    }

    private static LayoutConfig layout(String declaration) {
        return ElementDeclaration.of(declaration).layout();
    }

    private static List<Integer> padding(String declaration) {
        var padding = layout(declaration).padding();
        return List.of(padding.left(), padding.top(), padding.right(), padding.bottom());
    }

    private static List<Integer> margin(String declaration) {
        var margin = layout(declaration).margin();
        return List.of(margin.left(), margin.top(), margin.right(), margin.bottom());
    }

    private static void assertColor(float r, float g, float b, float a, Color color) {
        assertEquals(List.of(r, g, b, a), List.of(color.r(), color.g(), color.b(), color.a()));
    }

    @Test
    void sizes() {
        assertEquals(Sizing.fit(), layout("wrap").sizing());
        assertEquals(Sizing.grow(), layout("grow").sizing());
        assertEquals(new Sizing(SizingAxis.fixed(20), SizingAxis.percent(0.5f)), layout("w-[20px] h-[50%]").sizing());
        assertEquals(new Sizing(SizingAxis.grow(), SizingAxis.fit()), layout("grow-x fit-y").sizing());
        assertEquals(new Sizing(SizingAxis.grow(10, 30), SizingAxis.fit(5, Float.MAX_VALUE)), layout("min-grow-x-[10px] max-grow-x-[30px] min-fit-y-[5]").sizing());
        assertEquals(SizingAxis.percent(0.5f).withMin(10).withMax(90), layout("w-[50%] min-w-[10px] max-w-[90px]").sizing().width());
    }

    @Test
    void spacing() {
        assertEquals(List.of(4, 4, 4, 4), padding("p-[4px]"));
        assertEquals(List.of(1, 3, 2, 4), padding("pl-[1px] pr-[2px] pt-[3px] pb-[4px]"));
        assertEquals(List.of(8, 6, 8, 6), padding("p-[4px] px-[8px] py-[6px]")); //later ones win
        assertEquals(List.of(4, 4, 4, 4), margin("m-[4px]"));
        assertEquals(List.of(1, 3, 2, 4), margin("ml-[1px] mr-[2px] mt-[3px] mb-[4px]"));
        assertEquals(List.of(8, 6, 8, 6), margin("mx-[8px] my-[6px]"));
        assertEquals(5, layout("gap-[5px]").childGap());
    }

    @Test
    void arrangesChildren() {
        var layout = layout("layout-[ttb] align-x-[center] align-y-[bottom] wrap aspect-[16/9]");
        assertEquals(UI.LayoutDirection.TOP_TO_BOTTOM, layout.layoutDirection());
        assertEquals(new ChildAlignment(UI.HorizontalAlignment.CENTER, UI.VerticalAlignment.BOTTOM), layout.childAlignment());
        assertTrue(layout.wrap());
        assertEquals(16 / 9f, layout.aspectRatio());
        assertEquals(1.5f, layout("aspect-[1.5]").aspectRatio());
        assertEquals(UI.LayoutDirection.LEFT_TO_RIGHT, layout("gap-[1px]").layoutDirection());
    }

    @Test
    void paints() {
        var element = ElementDeclaration.of("bg-[1,0.5,0] border-color-[0,0,1,0.5] border-width-[2px] bordert-width-[3px] rounded-[4px] roundedt-[6px]");
        assertColor(1, 0.5f, 0, 1, element.backgroundColor());
        assertColor(0, 0, 1, 0.5f, element.border().color());
        var width = element.border().width();
        assertEquals(List.of(2, 3, 2, 2), List.of(width.left(), width.top(), width.right(), width.bottom()));
        var corners = element.cornerRadius();
        assertEquals(List.of(6f, 6f, 4f, 4f), List.of(corners.topLeft(), corners.topRight(), corners.bottomLeft(), corners.bottomRight()));
    }

    @Test
    void images() {
        var image = ElementDeclaration.of("img-[game:texture:panel] atlas-[game:atlas:ui] img-slice-[1,2,3,4]").image();
        assertEquals(new Identifier("game", "texture", "panel"), image.imageIdentifier());
        assertEquals(new Identifier("game", "atlas", "ui"), image.atlasIdentifier());
        assertEquals(new NineSlice(1, 2, 3, 4, false), image.slice());
        assertEquals(new NineSlice(5, 5, 5, 5, true), ElementDeclaration.of("img-[game:texture:panel] img-slice-tile-[5]").image().slice());
    }

    @Test
    void floatsAndClips() {
        var floating = ElementDeclaration.of("float-element-[7] attach-[bottom] to-[top_right] float-offset-x-[3px] float-offset-y-[-2px] z-[9] pointer-passthrough clip-to-parent").floating();
        assertEquals(UI.FloatingAttachToElement.ELEMENT_WITH_ID, floating.attachTo());
        assertEquals(7, floating.parentId());
        assertEquals(new FloatingAttachPoints(UI.FloatingAttachPointType.BOTTOM, UI.FloatingAttachPointType.TOP_RIGHT), floating.attachPoints());
        assertEquals(new Vector2f(3, -2), floating.offset());
        assertEquals(9, floating.zIndex());
        assertEquals(UI.PointerCaptureMode.PASSTHROUGH, floating.pointerCaptureMode());
        assertEquals(UI.FloatingClipToElement.ATTACHED_PARENT, floating.clipTo());

        var clip = ElementDeclaration.of("clip-y clip-offset-y-[12px]").clip();
        assertFalse(clip.horizontal());
        assertTrue(clip.vertical());
        assertEquals(new Vector2f(0, 12), clip.childOffset());
    }

    @Test
    void text() {
        var text = TextElementConfig.of("text-color-[1,0,0] font-[game:font:title] text-size-[24px] letter-spacing-[2px] line-height-[30px]");
        assertColor(1, 0, 0, 1, text.textColor());
        assertEquals(new Identifier("game", "font", "title"), text.fontIdentifier());
        assertEquals(List.of(24, 2, 30), List.of(text.fontSize(), text.letterSpacing(), text.lineHeight()));
        assertEquals(16, TextElementConfig.of("font-[game:font:title]").fontSize());
        assertThrows(RuntimeException.class, () -> TextElementConfig.of("text-size-[24px]")); //without a font
    }

    private static TextElementConfig textWith(String declaration) {
        return TextElementConfig.of("font-[game:font:title] " + declaration);
    }

    @Test
    void textAlignsAndWraps() {
        for (var alignment : UI.TextAlignment.values()) {
            assertEquals(alignment, textWith("text-" + alignment.name().toLowerCase(Locale.ROOT)).textAlignment());
            assertEquals(alignment, textWith(UI.textAlignment(alignment)).textAlignment());
        }
        for (var mode : UI.TextWrapMode.values()) {
            assertEquals(mode, textWith("text-wrap-" + mode.name().toLowerCase(Locale.ROOT)).wrapMode());
            assertEquals(mode, textWith(UI.textWrap(mode)).wrapMode());
        }
    }

    @Test
    void directionsReadBackAsWritten() {
        for (var direction : UI.LayoutDirection.values()) assertEquals(direction, layout("layout-[" + direction.toProp() + "]").layoutDirection());
    }

    @Test
    void parsesEachDeclarationOnce() {
        assertSame(ElementDeclaration.of("grow p-[4px]"), ElementDeclaration.of("grow p-[4px]"));
        assertSame(TextElementConfig.of("font-[game:font:title]"), TextElementConfig.of("font-[game:font:title]"));
    }
}
