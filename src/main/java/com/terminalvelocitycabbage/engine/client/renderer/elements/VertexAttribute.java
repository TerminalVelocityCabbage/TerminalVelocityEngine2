package com.terminalvelocitycabbage.engine.client.renderer.elements;

import com.terminalvelocitycabbage.engine.debug.Log;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.GL_HALF_FLOAT;
import static org.lwjgl.opengl.GL33.GL_INT_2_10_10_10_REV;
import static org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_2_10_10_10_REV;

/**
 * One input of a vertex shader: its name in the shader, its GLSL type, and how its data is stored per vertex. The built-in
 * attributes below store floats; create others (they need not be built in, so mods can add their own) to store smaller types,
 * such as a normal packed into one int or a color as four bytes, so meshes take less memory and upload faster. See
 * {@link VertexPacking} for converting values to those types.
 */
public final class VertexAttribute {

    public static final VertexAttribute XYZ_POSITION = new VertexAttribute("position", "position", "vec3", 3, false);
    public static final VertexAttribute UV = new VertexAttribute("uv", "textureCoord", "vec2", 2, false);
    public static final VertexAttribute XYZ_NORMAL = new VertexAttribute("normal", "normal", "vec3", 3, true);
    public static final VertexAttribute RGBA_COLOR = new VertexAttribute("color_rgba", "color", "vec4", 4, false);
    public static final VertexAttribute RGB_COLOR = new VertexAttribute("color_rgb", "color", "vec3", 3, false);
    public static final VertexAttribute BONE_INDEX = new VertexAttribute("bone_index", "boneIndex", "float", 1, false);
    public static final VertexAttribute AMBIENT_OCCLUSION = new VertexAttribute("ambient_occlusion", "ambientOcclusion", "float", 1, false);

    /**
     * How each component of an attribute is stored, and so how many bytes it takes. The packed types hold four components in one
     * 32-bit int: x, y and z in 10 bits each from the lowest bit up, and w in the top 2.
     */
    public enum Type {
        FLOAT(GL_FLOAT, 4, false, false),
        HALF_FLOAT(GL_HALF_FLOAT, 2, false, false),
        BYTE(GL_BYTE, 1, true, false),
        UNSIGNED_BYTE(GL_UNSIGNED_BYTE, 1, true, false),
        SHORT(GL_SHORT, 2, true, false),
        UNSIGNED_SHORT(GL_UNSIGNED_SHORT, 2, true, false),
        INT(GL_INT, 4, true, false),
        UNSIGNED_INT(GL_UNSIGNED_INT, 4, true, false),
        INT_2_10_10_10(GL_INT_2_10_10_10_REV, 4, false, true),
        UNSIGNED_INT_2_10_10_10(GL_UNSIGNED_INT_2_10_10_10_REV, 4, false, true);

        private final int glType;
        private final int bytes; // per component, or for the whole attribute if packed
        private final boolean integer; // can be read as integers in the shader
        private final boolean packed;

        Type(int glType, int bytes, boolean integer, boolean packed) {
            this.glType = glType;
            this.bytes = bytes;
            this.integer = integer;
            this.packed = packed;
        }

        public int getGlType() {
            return glType;
        }
    }

    private final String name;
    private final String uniformName;
    private final String glslType;
    private final int components;
    private final Type type;
    private final boolean normalized;
    private final boolean integer;

    /**
     * An attribute of floats, as the built-in ones are
     */
    public VertexAttribute(String name, String uniformName, String glslType, int components, boolean normalized) {
        this(name, uniformName, glslType, components, Type.FLOAT, normalized, false);
    }

    /**
     * @param name A name for logs and lookups
     * @param uniformName The name of the input in the vertex shader
     * @param glslType The input's type in the vertex shader: a float type (float, vec3, ...) unless integer is true, then an int
     *                 type (int, uint, ivec4, uvec2, ...)
     * @param components How many values each vertex holds, 1 to 4; 4 for the packed types
     * @param type How each value is stored
     * @param normalized For integer types read as floats: whether the shader sees them mapped to 0..1 (unsigned) or -1..1
     *                   (signed) instead of their whole value. Ignored for float types
     * @param integer Whether the shader reads the values as integers rather than floats; only for the integer types
     */
    public VertexAttribute(String name, String uniformName, String glslType, int components, Type type, boolean normalized, boolean integer) {
        if (components < 1 || components > 4) Log.crash("Vertex attribute " + name + " has " + components + " components, it may have 1 to 4");
        if (type.packed && components != 4) Log.crash("Vertex attribute " + name + " is packed as " + type + ", which holds 4 components, not " + components);
        if (integer && !type.integer) Log.crash("Vertex attribute " + name + " is read as integers but stored as " + type + ", which isn't an integer type");
        this.name = name;
        this.uniformName = uniformName;
        this.glslType = glslType;
        this.components = components;
        this.type = type;
        this.normalized = normalized;
        this.integer = integer;
    }

    public String getName() {
        return name;
    }

    public int getNumComponents() {
        return components;
    }

    public int getComponents() {
        return components;
    }

    /**
     * @return How many bytes this attribute takes per vertex
     */
    public int getByteSize() {
        return type.packed ? type.bytes : type.bytes * components;
    }

    public Type getType() {
        return type;
    }

    public boolean isNormalized() {
        return normalized;
    }

    /**
     * @return Whether the shader reads this attribute as integers
     */
    public boolean isInteger() {
        return integer;
    }

    public String getUniformName() {
        return uniformName;
    }

    public String getGlslType() {
        return glslType;
    }

    @Override
    public String toString() {
        return "VertexAttribute{" +
                "name='" + name + '\'' +
                ", components=" + components +
                ", type=" + type +
                ", normalized=" + normalized +
                ", integer=" + integer +
                ", uniformName='" + uniformName +
                ", glslType='" + glslType +
                '}';
    }
}
