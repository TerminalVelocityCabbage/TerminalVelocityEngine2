package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.ui.data.configs.TextElementConfig;
import org.lwjgl.nanovg.NVGGlyphPosition;
import org.lwjgl.nanovg.NVGTextRow;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.nanovg.NanoVG.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.MemoryUtil.memByteBuffer;

/**
 * Where NanoVG puts each character of a text element's text once it wraps it, to turn a point into a character index
 * and a range of characters into rectangles for selecting. Only for left aligned, top aligned text, with the font,
 * size, spacing and line height of the config already set on the NanoVG context.
 */
final class TextRows {

    // One wrapped row: the characters [start, end) in it, its top edge, and for each glyph its character and horizontal extent
    private record Row(int start, int end, float top, int[] chars, float[] left, float[] right) {
    }

    private final List<Row> rows = new ArrayList<>();
    private final float rowHeight;

    TextRows(long nvg, String text, TextElementConfig config, float x, float y, float width) {
        float[] lineHeight = new float[1];
        nvgTextMetrics(nvg, new float[1], new float[1], lineHeight);
        // nvgTextBox moves down a line at a time by the font's line height times the line height set
        rowHeight = lineHeight[0] * (config.lineHeight() > 0 ? config.lineHeight() / (float) config.fontSize() : 1.0f);
        if (text.isEmpty()) return;
        try (MemoryStack stack = stackPush()) {
            var bytes = stack.UTF8(text, false);
            long base = memAddress(bytes);
            // NanoVG speaks UTF-8 byte offsets, this speaks character indices
            int[] charAt = new int[bytes.remaining() + 1];
            int offset = 0;
            for (int i = 0; i < text.length(); ) {
                int codePoint = text.codePointAt(i);
                int size = codePoint < 0x80 ? 1 : codePoint < 0x800 ? 2 : codePoint < 0x10000 ? 3 : 4;
                for (int k = 0; k < size; k++) charAt[offset + k] = i;
                offset += size;
                i += Character.charCount(codePoint);
            }
            charAt[offset] = text.length();
            // wrapped to the element's width as nvgTextBox does when drawing it, or one row when it doesn't wrap
            float breakWidth = config.wrapMode() == UI.TextWrapMode.NONE ? 1e9f : width;
            try (var textRows = NVGTextRow.malloc(Math.min(bytes.remaining() + 1, 512))) {
                int count = nvgTextBreakLines(nvg, bytes, breakWidth, textRows);
                for (int r = 0; r < count; r++) {
                    var row = textRows.get(r);
                    int start = (int) (row.start() - base), end = (int) (row.end() - base);
                    float top = y + r * rowHeight;
                    try (var glyphs = NVGGlyphPosition.malloc(Math.max(end - start, 1))) {
                        int glyphCount = end > start ? nvgTextGlyphPositions(nvg, x, top, memByteBuffer(row.start(), end - start), glyphs) : 0;
                        int[] chars = new int[glyphCount];
                        float[] left = new float[glyphCount], right = new float[glyphCount];
                        for (int g = 0; g < glyphCount; g++) {
                            var glyph = glyphs.get(g);
                            chars[g] = charAt[(int) (glyph.str() - base)];
                            left[g] = glyph.minx();
                            right[g] = glyph.maxx();
                        }
                        rows.add(new Row(charAt[start], charAt[end], top, chars, left, right));
                    }
                }
            }
        }
    }

    // The character index nearest the point: the row at its height, then the gap between glyphs at its x
    int indexAt(float px, float py, float top) {
        if (rows.isEmpty()) return 0;
        int r = Math.max(0, Math.min(rows.size() - 1, (int) Math.floor((py - top) / rowHeight)));
        var row = rows.get(r);
        for (int g = 0; g < row.chars().length; g++) {
            if (px < (row.left()[g] + row.right()[g]) / 2) return row.chars()[g];
        }
        return row.end();
    }

    // Fills the characters [from, to) with the color already set on the NanoVG context, a rectangle per row they touch
    void highlight(long nvg, int from, int to) {
        for (var row : rows) {
            int a = Math.max(from, row.start()), b = Math.min(to, row.end());
            if (a >= b) continue;
            float x0 = edgeAt(row, a), x1 = edgeAt(row, b);
            nvgBeginPath(nvg);
            nvgRect(nvg, x0, row.top(), x1 - x0, rowHeight);
            nvgFill(nvg);
        }
    }

    // The left edge of the character in the row, or the row's right edge past its last
    private static float edgeAt(Row row, int index) {
        for (int g = 0; g < row.chars().length; g++) {
            if (row.chars()[g] >= index) return row.left()[g];
        }
        return row.chars().length == 0 ? 0 : row.right()[row.chars().length - 1];
    }
}
