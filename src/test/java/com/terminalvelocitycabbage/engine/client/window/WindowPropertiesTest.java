package com.terminalvelocitycabbage.engine.client.window;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WindowPropertiesTest {

    private final WindowProperties window = new WindowProperties(600, 400, "Test", null);

    //What a window's thread does each frame, given the size the window really has
    private boolean frame(int width, int height) {
        window.resize(width, height);
        boolean resized = window.isResized();
        window.endFrame();
        return resized;
    }

    private void assertSize(int width, int height) {
        assertEquals(width, window.getWidth());
        assertEquals(height, window.getHeight());
    }

    //renderers set their viewport and projection up from it
    @Test
    void theFirstFrameIsAResize() {
        assertTrue(frame(600, 400));
        assertFalse(frame(600, 400));
        assertSize(600, 400);
    }

    @Test
    void aResizeIsReportedOnce() {
        frame(600, 400);
        assertTrue(frame(800, 600));
        assertFalse(frame(800, 600));
        assertFalse(frame(800, 600));
        assertTrue(frame(800, 700)); //one side is enough
        assertSize(800, 700);
    }

    @Test
    void aResizeThatRevertsIsSeen() {
        frame(600, 400);
        assertTrue(frame(800, 600));
        assertTrue(frame(600, 400));
        assertSize(600, 400);
        assertFalse(frame(600, 400));
    }

    @Test
    void copiesKeepTheirSettings() {
        window.setVsync(false);
        var copy = new WindowProperties(window);
        assertEquals("Test", copy.getTitle());
        assertEquals(600, copy.getWidth());
        assertFalse(copy.isVsync());
        copy.resize(1, 1);
        assertSize(600, 400);
    }
}
