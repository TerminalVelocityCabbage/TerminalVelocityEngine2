package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.ui.data.ElementDeclaration;
import com.terminalvelocitycabbage.engine.client.ui.data.LayoutElement;
import com.terminalvelocitycabbage.engine.client.ui.data.configs.TextElementConfig;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FloatingLayoutTest {

    private static final UILayoutEngine.LayoutDataSource NO_TEXT = new UILayoutEngine.LayoutDataSource() {
        @Override
        public Vector2f measureText(String text, TextElementConfig config, float maxWidth) {
            return new Vector2f();
        }

        @Override
        public Vector2f getImageDimensions(Identifier image, Identifier atlas) {
            return new Vector2f();
        }
    };

    @Test
    void paddedFitElementAnchorsByItsFullSize() {
        var context = new UIContext();
        context.beginFrame(400, 300, 1);
        var bar = new LayoutElement(1, ElementDeclaration.of("float-root attach-[bottom] to-[bottom] fit p-[4px] layout-[ltr]"), context.getRootElement());
        context.getRootElement().children().add(bar);
        for (int i = 0; i < 3; i++) bar.children().add(new LayoutElement(2 + i, ElementDeclaration.of("w-[20px] h-[20px]"), bar));
        new UILayoutEngine(NO_TEXT).runLayout(context.getRootElement(), 400, 300);
        assertEquals(68, bar.getWidth());
        assertEquals(28, bar.getHeight());
        assertEquals(166, bar.getX());
        assertEquals(272, bar.getY());
        assertEquals(190, bar.children().get(1).getX());
    }
}
