package com.terminalvelocitycabbage.engine.client.renderer.elements;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The packed values decoded the way the GPU reads a normalized attribute, and a mixed format's byte layout
public class VertexPackingTest {

    // A signed component of bits bits at shift in value, as the GPU normalizes it: max(c / (2^(bits-1) - 1), -1)
    private static float signed(int value, int shift, int bits) {
        int c = value << 32 - shift - bits >> 32 - bits; // sign extended
        return Math.max(c / (float) ((1 << bits - 1) - 1), -1);
    }

    @Test
    void normalSurvivesPacking() {
        // a rotated cuboid's face: not along an axis, and not unit length
        float x = 0.3f, y = -0.8f, z = 0.52f, length = (float) Math.sqrt(x * x + y * y + z * z);
        int packed = VertexPacking.normal(x, y, z);
        assertEquals(x / length, signed(packed, 0, 10), 2e-3);
        assertEquals(y / length, signed(packed, 10, 10), 2e-3);
        assertEquals(z / length, signed(packed, 20, 10), 2e-3);
        assertEquals(0, signed(packed, 30, 2));
    }

    @Test
    void signedEndsAreExact() {
        int packed = VertexPacking.snorm2101010(-1, 1, 0, -1);
        assertEquals(-1, signed(packed, 0, 10));
        assertEquals(1, signed(packed, 10, 10));
        assertEquals(0, signed(packed, 20, 10));
        assertEquals(-1, signed(packed, 30, 2));
    }

    @Test
    void unsignedBytesLieLowestFirst() {
        int packed = VertexPacking.unorm8x4(1, 0, 0.5f, 2); // 2 clamps to 1
        assertEquals(0xFF, packed & 0xFF);
        assertEquals(0, packed >> 8 & 0xFF);
        assertEquals(128, packed >> 16 & 0xFF);
        assertEquals(0xFF, packed >>> 24);
        assertEquals((byte) 0xFF, VertexPacking.unorm8(1));
        assertEquals(Short.MAX_VALUE, VertexPacking.snorm16(1));
        assertEquals(-Short.MAX_VALUE, VertexPacking.snorm16(-1));
    }

    @Test
    void formatLaysOutBytes() {
        var normal = new VertexAttribute("packed_normal", "normal", "vec4", 4, VertexAttribute.Type.INT_2_10_10_10, true, false);
        var color = new VertexAttribute("packed_color", "color", "vec4", 4, VertexAttribute.Type.UNSIGNED_BYTE, true, false);
        var texture = new VertexAttribute("texture_index", "textureIndex", "uint", 1, VertexAttribute.Type.UNSIGNED_INT, false, true);
        var format = VertexFormat.builder().addElement(VertexAttribute.XYZ_POSITION).addElement(normal).addElement(color).addElement(texture).build();
        assertEquals(12 + 4 + 4 + 4, format.getStride());
        assertEquals(0, format.getByteOffset(VertexAttribute.XYZ_POSITION));
        assertEquals(12, format.getByteOffset(normal));
        assertEquals(16, format.getByteOffset(color));
        assertEquals(20, format.getByteOffset(texture));
        assertFalse(format.isFloats());
        assertTrue(VertexFormat.builder().addElement(VertexAttribute.XYZ_POSITION).build().isFloats());
    }
}
