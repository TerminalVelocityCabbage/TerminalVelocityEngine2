package scratch;

import com.terminalvelocitycabbage.engine.client.ui.UI;
import com.terminalvelocitycabbage.engine.client.ui.UILayoutEngine;
import com.terminalvelocitycabbage.engine.client.ui.data.*;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.*;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

public class ChatLayoutScratchTest {
    static LayoutElement el(LayoutElement parent, int id, ElementDeclaration d) {
        var e = new LayoutElement(id, d, parent);
        parent.children().add(e);
        return e;
    }
    static ElementDeclaration d(SizingAxis w, SizingAxis h, UI.LayoutDirection dir, boolean floating) {
        var b = ElementDeclaration.builder();
        b.layoutBuilder().sizing(new Sizing(w, h)).layoutDirection(dir).childGap(4).padding(new Padding().all(8));
        if (floating) b.floatingBuilder().attachTo(UI.FloatingAttachToElement.ELEMENT_WITH_ID, 1).attachPoints(new FloatingAttachPoints(UI.FloatingAttachPointType.BOTTOM_LEFT, UI.FloatingAttachPointType.BOTTOM_LEFT));
        return b.build();
    }
    static void txt(LayoutElement parent, int id, String s) {
        parent.children().add(new LayoutElement(id, s, TextElementConfig.builder().fontIdentifier(new Identifier("t","font","f")).fontSize(16).wrapMode(UI.TextWrapMode.WORDS).build(), parent));
    }
    static void dump(LayoutElement e, String ind) {
        System.out.println("DUMP" + ind + e.id() + " " + (e.isText() ? e.text() : "") + " x=" + e.getX() + " y=" + e.getY() + " w=" + e.getWidth() + " h=" + e.getHeight());
        e.children().forEach(c -> dump(c, ind + "  "));
    }
    @Test
    void layout() {
        var root = new LayoutElement(1, d(SizingAxis.fixed(1280), SizingAxis.fixed(720), UI.LayoutDirection.TOP_TO_BOTTOM, false), null);
        var panel = el(root, 2, d(SizingAxis.fixed(400), SizingAxis.fit(), UI.LayoutDirection.TOP_TO_BOTTOM, true));
        var scroll = el(panel, 3, d(SizingAxis.grow(), SizingAxis.fit().withMax(220), UI.LayoutDirection.TOP_TO_BOTTOM, false));
        var content = el(scroll, 4, d(SizingAxis.grow(), SizingAxis.fit(), UI.LayoutDirection.TOP_TO_BOTTOM, false));
        for (int i = 0; i < 5; i++) txt(content, 10 + i, "message number " + i);
        txt(panel, 20, "/tp bob");
        new UILayoutEngine(new UILayoutEngine.LayoutDataSource() {
            public Vector2f measureText(String t, TextElementConfig c, float w) { float tw = t.length() * 8; int lines = (int) Math.ceil(tw / Math.max(w, 1)); return new Vector2f(Math.min(tw, w), 16 * Math.max(1, lines)); }
            public Vector2f getImageDimensions(Identifier a, Identifier b) { return new Vector2f(); }
        }).runLayout(root, 1280, 720);
        dump(root, "");
    }
}
