package com.terminalvelocitycabbage.engine.client.ui.data;

/**
 * How an image fills an element of any size without distorting its frame: its corners are drawn at their own size, one texture
 * pixel to a UI unit, its edges fill the length between them and its middle the rest.
 * @param left The width of the left corners and edge, in texture pixels, and so on for the other sides. All 0 leaves only a middle.
 * @param tile Whether the edges and middle repeat at their own size, which keeps a pattern's pixels square, or else stretch.
 */
public record NineSlice(int left, int top, int right, int bottom, boolean tile) {

    /**
     * A part of the image and where it goes, both in units from the image's or element's top left.
     */
    public record Patch(float sourceX, float sourceY, float sourceWidth, float sourceHeight, float x, float y, float width, float height) {
    }

    @FunctionalInterface
    public interface PatchConsumer {
        void accept(Patch patch);
    }

    /**
     * Cuts an image up to cover an element. An element smaller than two corners gets each cut short to half of it.
     */
    public void forEachPatch(float imageWidth, float imageHeight, float width, float height, PatchConsumer consumer) {
        float[][] columns = spans(left, right, imageWidth, width), rows = spans(top, bottom, imageHeight, height);
        for (var row : rows) {
            for (var column : columns) consumer.accept(new Patch(column[0], row[0], column[1], row[1], column[2], row[2], column[3], row[3]));
        }
    }

    // Along one axis, each span as where it starts in the image and its length there, then the same in the element
    private float[][] spans(int near, int far, float image, float size) {
        float middle = image - near - far;
        float nearSize = Math.min(near, near + far > size ? size * near / (near + far) : near), farSize = Math.min(far, size - nearSize);
        float length = size - nearSize - farSize;
        int count = middle <= 0 || length <= 0 ? 0 : tile ? (int) Math.ceil(length / middle) : 1;
        var spans = new float[count + 2][];
        spans[0] = new float[]{0, nearSize, 0, nearSize};
        for (int i = 0; i < count; i++) {
            float at = i * middle, part = tile ? Math.min(middle, length - at) : length; // the last repeat is cut off, not squeezed
            spans[i + 1] = new float[]{near, tile ? part : middle, nearSize + at, part};
        }
        spans[count + 1] = new float[]{image - farSize, farSize, size - farSize, farSize};
        return spans;
    }
}
