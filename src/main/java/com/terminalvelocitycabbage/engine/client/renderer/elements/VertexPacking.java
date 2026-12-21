package com.terminalvelocitycabbage.engine.client.renderer.elements;

/**
 * Converts values to the smaller types a {@link VertexAttribute} can store, for writing into a mesh's vertex data. The
 * normalized conversions are the ones the GPU reverses for a normalized attribute: unsigned values map 0..1 onto the type's
 * whole range, signed ones -1..1. Values outside those ranges are clamped. Ints that hold several components lay them out
 * from the lowest bit up, so write them with {@link java.nio.ByteBuffer#putInt} into a little-endian buffer (native order on
 * the platforms LWJGL runs on).
 */
public final class VertexPacking {

    private VertexPacking() {
    }

    /**
     * @return value (0..1) as an {@link VertexAttribute.Type#UNSIGNED_BYTE}, for a normalized attribute
     */
    public static byte unorm8(float value) {
        return (byte) unsigned(value, 8);
    }

    /**
     * @return value (-1..1) as a {@link VertexAttribute.Type#BYTE}, for a normalized attribute
     */
    public static byte snorm8(float value) {
        return (byte) signed(value, 8);
    }

    /**
     * @return value (0..1) as an {@link VertexAttribute.Type#UNSIGNED_SHORT}, for a normalized attribute
     */
    public static short unorm16(float value) {
        return (short) unsigned(value, 16);
    }

    /**
     * @return value (-1..1) as a {@link VertexAttribute.Type#SHORT}, for a normalized attribute
     */
    public static short snorm16(float value) {
        return (short) signed(value, 16);
    }

    /**
     * @return value as a {@link VertexAttribute.Type#HALF_FLOAT}: about 3 significant digits, up to 65504
     */
    public static short half(float value) {
        return Float.floatToFloat16(value);
    }

    /**
     * Four 0..1 values, such as an rgba color, as one int holding four {@link VertexAttribute.Type#UNSIGNED_BYTE}s, x lowest,
     * for a normalized 4 component attribute
     */
    public static int unorm8x4(float x, float y, float z, float w) {
        return unsigned(x, 8) | unsigned(y, 8) << 8 | unsigned(z, 8) << 16 | unsigned(w, 8) << 24;
    }

    /**
     * A direction of any length as an {@link VertexAttribute.Type#INT_2_10_10_10} with w 0, for a normalized 4 component
     * attribute: about 0.1 degrees of precision in 4 bytes, instead of 12 for three floats
     */
    public static int normal(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length > 0) {
            x /= length;
            y /= length;
            z /= length;
        }
        return snorm2101010(x, y, z, 0);
    }

    /**
     * Three -1..1 values in 10 bits each and a fourth in 2 bits (-1, 0 or 1), as an {@link VertexAttribute.Type#INT_2_10_10_10},
     * for a normalized 4 component attribute
     */
    public static int snorm2101010(float x, float y, float z, float w) {
        return signed(x, 10) | signed(y, 10) << 10 | signed(z, 10) << 20 | signed(w, 2) << 30;
    }

    /**
     * Three 0..1 values in 10 bits each and a fourth in 2 bits (0, 1/3, 2/3 or 1), as an
     * {@link VertexAttribute.Type#UNSIGNED_INT_2_10_10_10}, for a normalized 4 component attribute
     */
    public static int unorm2101010(float x, float y, float z, float w) {
        return unsigned(x, 10) | unsigned(y, 10) << 10 | unsigned(z, 10) << 20 | unsigned(w, 2) << 30;
    }

    //The low bits bits of value (0..1) scaled to 0..2^bits - 1
    private static int unsigned(float value, int bits) {
        int max = (1 << bits) - 1;
        return Math.round(Math.clamp(value, 0f, 1f) * max);
    }

    //The low bits bits of value (-1..1) scaled to -(2^(bits - 1) - 1)..2^(bits - 1) - 1, as two's complement
    private static int signed(float value, int bits) {
        int max = (1 << bits - 1) - 1;
        return Math.round(Math.clamp(value, -1f, 1f) * max) & (1 << bits) - 1;
    }
}
