package com.terminalvelocitycabbage.engine.client.renderer.model.formats;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlFormat;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A cube the way files write one, whether in a model file or in any other file a game has cubes in. Everything is in pixels.
 *
 * @param name     what its file calls it, or null
 * @param from     its lowest corner
 * @param to       its highest corner. One axis may be level with from, for a plane
 * @param grow     how much thicker it is on each side than from and to say, which leaves its texture as it is
 * @param rotation degrees, applied around x, then y, then z
 * @param pivot    the point it turns around, its middle unless its file says
 * @param texture  the name its model has for the texture of every face, or null
 * @param faces    those it has, by name
 * @param traits   every key that isn't one of {@link #KEYS}, for the game to give a meaning to
 */
public record ModelCube(
        String name,
        Vector3f from,
        Vector3f to,
        Vector3f grow,
        Vector3f rotation,
        Vector3f pivot,
        String texture,
        Map<String, Face> faces,
        Config traits
) {

    /**
     * @param texture its own or its cube's, or null
     * @param uv      the part of the texture it shows, [u1, v1, u2, v2] from its top left to its bottom right as seen from outside, or null if the file doesn't say
     * @param rotate  quarter turns of the texture in degrees
     * @param traits  every key that isn't one of {@link #FACE_KEYS}
     */
    public record Face(String texture, float[] uv, int rotate, Config traits) {}

    /** Toward +x, -x, +y, -y, +z and -z */
    public static final List<String> FACES = List.of("east", "west", "top", "bottom", "south", "north");
    public static final Set<String> KEYS = Set.of("name", "from", "to", "grow", "rotation", "pivot", "texture", "uv", "mirror", "east", "west", "top", "bottom", "south", "north");
    public static final Set<String> FACE_KEYS = Set.of("texture", "uv", "rotate");

    private static final float ROUNDING = 0.001f; // of sizes that are whole but for floating point errors

    public Vector3f size() {
        return new Vector3f(to).sub(from);
    }

    public boolean isTurned() {
        return rotation.x != 0 || rotation.y != 0 || rotation.z != 0;
    }

    /** How many pixels of texture a length takes, as half a pixel still shows one */
    public static int pixels(float length) {
        return (int) Math.ceil(length - ROUNDING);
    }

    /**
     * Reads a cube's table.
     *
     * @throws IllegalArgumentException starting with the key that is wrong
     */
    public static ModelCube of(Config config) {
        var left = copy(config);
        float[] a = numbers(left, "from", null, "[x, y, z]"), b = numbers(left, "to", null, "[x, y, z]");
        Vector3f from = new Vector3f(a).min(new Vector3f(b)), to = new Vector3f(a).max(new Vector3f(b)); // whichever corners they are
        var size = new Vector3f(to).sub(from);
        if ((size.x == 0 ? 1 : 0) + (size.y == 0 ? 1 : 0) + (size.z == 0 ? 1 : 0) > 1) throw new IllegalArgumentException("to is level with from on more than one axis, so the cube has no area");
        var grow = left.get("grow") instanceof Number ? new Vector3f(left.<Number>remove("grow").floatValue()) : new Vector3f(numbers(left, "grow", new float[3], "[x, y, z]"));
        var rotation = new Vector3f(numbers(left, "rotation", new float[3], "[x, y, z]"));
        var pivot = left.contains("pivot") ? new Vector3f(numbers(left, "pivot", null, "[x, y, z]")) : new Vector3f(from).add(to).mul(0.5f);
        String name = text(left, "name"), texture = text(left, "texture");
        boolean mirror = Boolean.TRUE.equals(left.remove("mirror"));
        Object uv = left.remove("uv");
        if (mirror && !(uv instanceof List<?> corner && corner.size() == 2)) throw new IllegalArgumentException("mirror is set, but there is no uv = [u, v] for the corner of the layout to mirror");

        Map<String, Face> faces = new LinkedHashMap<>();
        int x = pixels(size.x), y = pixels(size.y), z = pixels(size.z);
        for (var side : FACES) {
            Object given = left.remove(side);
            if (Boolean.FALSE.equals(given)) continue;
            int width = side.equals("east") || side.equals("west") ? z : x, height = side.equals("top") || side.equals("bottom") ? z : y;
            if (width == 0 || height == 0) { // the edge of a plane
                if (given != null) throw new IllegalArgumentException(side + " is set, but the cube is flat, so it has no " + side + " face. Remove it");
                continue;
            }
            var face = given instanceof Config table ? copy(table) : TomlFormat.newConfig(LinkedHashMap::new);
            if (given instanceof List<?>) face.set("uv", given);
            else if (given instanceof String) face.set("texture", given);
            else if (given != null && !(given instanceof Config) && !(given instanceof Boolean)) throw wrong(side, "false, a texture's name, a uv such as [0, 8] or a table such as { uv = [0, 8], rotate = 90 }", given);
            var shown = face.contains("uv") ? corners(side + ".uv", face.remove("uv"), width, height)
                    : uv instanceof List<?> corner && corner.size() == 2 ? layout(side, corners("uv", uv, 0, 0), x, y, z, mirror) : uv == null ? null : corners("uv", uv, 0, 0);
            var own = text(face, "texture");
            Object rotate = face.remove("rotate");
            if (rotate != null && !(rotate instanceof Integer turn && turn >= 0 && turn < 360 && turn % 90 == 0)) throw wrong(side + ".rotate", "0, 90, 180 or 270", rotate);
            faces.put(side, new Face(own == null ? texture : own, shown, rotate == null ? 0 : (int) rotate, face));
        }
        return new ModelCube(name, from, to, grow, rotation, pivot, texture, faces, left);
    }

    // A face's part of the usual layout of a box, whose top left corner is at: west, south, east and north in a row, with top and bottom above the middle two
    private static float[] layout(String side, float[] at, int x, int y, int z, boolean mirror) {
        float u = at[0], v = at[1];
        float[] face = switch (mirror && side.equals("east") ? "west" : mirror && side.equals("west") ? "east" : side) {
            case "west" -> new float[] {u, v + z, u + z, v + z + y};
            case "south" -> new float[] {u + z, v + z, u + z + x, v + z + y};
            case "east" -> new float[] {u + z + x, v + z, u + 2 * z + x, v + z + y};
            case "north" -> new float[] {u + 2 * z + x, v + z, u + 2 * z + 2 * x, v + z + y};
            case "top" -> new float[] {u + z, v, u + z + x, v + z};
            default -> new float[] {u + z + x, v, u + z + 2 * x, v + z};
        };
        return mirror ? new float[] {face[2], face[1], face[0], face[3]} : face;
    }

    // Both corners of a uv, of which files can leave out the second where a face shows as many pixels as it is large
    private static float[] corners(String key, Object value, int width, int height) {
        if (!(value instanceof List<?> list) || list.size() != 2 && list.size() != 4 || !list.stream().allMatch(Number.class::isInstance)) throw wrong(key, "[u, v], or [u1, v1, u2, v2] to stretch it", value);
        float u = ((Number) list.get(0)).floatValue(), v = ((Number) list.get(1)).floatValue();
        return list.size() == 2 ? new float[] {u, v, u + width, v + height} : new float[] {u, v, ((Number) list.get(2)).floatValue(), ((Number) list.get(3)).floatValue()};
    }

    /** Takes a list of as many numbers as shape has out of a table. A null fallback makes it required */
    static float[] numbers(Config left, String key, float[] fallback, String shape) {
        Object value = left.remove(key);
        if (value == null && fallback != null) return fallback;
        if (value == null) throw new IllegalArgumentException(key + " is missing. It has to be " + shape);
        int count = shape.split(",").length;
        if (!(value instanceof List<?> list) || list.size() != count || !list.stream().allMatch(Number.class::isInstance)) throw wrong(key, count + " numbers, " + shape, value);
        float[] numbers = new float[count];
        for (int i = 0; i < count; i++) numbers[i] = ((Number) list.get(i)).floatValue();
        return numbers;
    }

    static String text(Config left, String key) {
        Object value = left.remove(key);
        if (value != null && !(value instanceof String)) throw wrong(key, "text in quotes", value);
        return (String) value;
    }

    static IllegalArgumentException wrong(String key, String needed, Object value) {
        return new IllegalArgumentException(key + " has to be " + needed + ", but is " + (value instanceof String ? "\"" + value + "\"" : value instanceof Config config ? config.valueMap() : value));
    }

    static CommentedConfig copy(Config config) {
        var copy = TomlFormat.newConfig(LinkedHashMap::new);
        copy.putAll(config);
        return copy;
    }
}
