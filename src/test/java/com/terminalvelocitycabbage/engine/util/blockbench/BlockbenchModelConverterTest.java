package com.terminalvelocitycabbage.engine.util.blockbench;

import com.electronwill.nightconfig.json.JsonFormat;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVModel;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVModel.TVModelCube;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVModel.TVModelCubeTextureMapping.TVModelFaceUV;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BlockbenchModelConverterTest {

    private static final float TOLERANCE = 0.0002f;

    // What a game reads from the file the converter writes for a model of these bones
    private static TVModel convert(String bones) {
        return TVModel.of("test", TomlFormat.instance().createParser().parse(write(bones)));
    }

    private static String write(String bones) {
        var json = JsonFormat.minimalInstance().createParser().parse("{\"minecraft:geometry\": [{\"description\": {\"texture_width\": 64, \"texture_height\": 32}, \"bones\": [" + bones + "]}]}");
        return LegibleToml.write(BlockbenchModelConverter.convertJsonToTveModel(json), 2);
    }

    private static TVModelCube cube(String cube) {
        return convert("{\"name\": \"bone\", \"pivot\": [0, 0, 0], \"cubes\": [" + cube + "]}").cubes().get("bone_cube");
    }

    private static void assertVector(float x, float y, float z, Vector3f vector) {
        assertTrue(vector.equals(new Vector3f(x, y, z), TOLERANCE), vector + " isn't " + x + ", " + y + ", " + z);
    }

    private static Optional<TVModelFaceUV> uv(int u1, int v1, int u2, int v2, int rotation) {
        return Optional.of(new TVModelFaceUV(new Vector2i(u1, v1), new Vector2i(u2, v2), rotation));
    }

    @Test
    public void writesALegibleFile() {
        assertEquals("""
                texture = "missing:texture"
                texture_size = [64, 32]

                [bone.body]
                position = [0, 1, 0]
                cube = [
                    { from = [0, 0, 0], to = [1, 1, 1], east = [0, 1], west = [2, 1], top = [2, 1, 1, 0], bottom = [2, 0], south = [3, 1], north = [1, 1] },
                    { from = [1, 0, 0], to = [2, 1, 0], south = false, north = [1, 0, 0, 1] },
                ]

                [bone.head]
                parent = "body"
                position = [0, 2.5, 0]
                anchors = { mouth = [1, 2, 3] }
                """, write("""
                {"name": "body", "pivot": [0, 1, 0], "cubes": [
                    {"origin": [0, 1, 0], "size": [1, 1, 1], "uv": [0, 0]},
                    {"origin": [1, 1, 0], "size": [1, 1, 0], "uv": {"north": {"uv": [0, 0], "uv_size": [1, 1]}}}
                ]},
                {"name": "head", "parent": "body", "pivot": [0, 3.5, 0], "locators": {"mouth": [1, 2, 3]}}"""));
    }

    @Test
    public void bonesKeepTheirParents() {
        var model = convert("{\"name\": \"body\", \"pivot\": [0, 1, 0], \"cubes\": [{\"origin\": [0, 1, 0], \"size\": [1, 1, 1], \"uv\": [0, 0]}]}, {\"name\": \"head\", \"parent\": \"body\", \"pivot\": [0, 3, 0]}");
        assertEquals(new Vector2i(64, 32), model.metadata().textureLayers().get("default"));
        assertEquals(Optional.of("body"), model.bones().get("head").parent());
        assertVector(0, 2, 0, model.bones().get("head").position());
    }

    // Textures have whole pixels, so cubes that don't are drawn from one a little larger
    @Test
    public void sizesCanHaveFractions() {
        var cube = cube("{\"origin\": [0, 0, 0], \"size\": [2.5, 3.1, 4.9], \"inflate\": 0.1, \"uv\": [0, 0]}");
        assertEquals(new Vector3i(3, 4, 5), cube.size());
        assertVector(-0.15f, -0.35f, 0.05f, cube.grow());
        assertVector(-0.25f, -0.45f, -0.05f, cube.offset());
    }

    @Test
    public void facesOfTheirOwnUv() {
        var faces = cube("""
                {"origin": [0, 0, 0], "size": [1, 1, 1], "uv": {
                    "west": {"uv": [0, 0], "uv_size": [8, 8]},
                    "east": {"uv": [8, 0], "uv_size": [8, 8]},
                    "down": {"uv": [0, 8], "uv_size": [8, 8], "rotation": 90}
                }}""").textures();
        assertEquals(uv(8, 0, 0, 8, 0), faces.pxFace());
        assertEquals(uv(16, 0, 8, 8, 0), faces.nxFace());
        assertEquals(uv(0, 16, 8, 8, 90), faces.nyFace());
        assertEquals(Optional.empty(), faces.pyFace());
    }

    @Test
    public void boxUv() {
        var faces = cube("{\"origin\": [0, 0, 0], \"size\": [1, 1, 1], \"uv\": [0, 0]}").textures();
        assertEquals(uv(0, 1, 1, 2, 0), faces.pxFace());
        assertEquals(uv(2, 1, 3, 2, 0), faces.nxFace());
        assertEquals(uv(2, 1, 1, 0, 0), faces.pyFace());
        assertEquals(uv(2, 0, 3, 1, 0), faces.nyFace());
    }

    @Test
    public void rotationsTurnTheOtherWay() {
        var model = convert("""
                {"name": "bone", "pivot": [0, 1, 0], "rotation": [10, 20, 30],
                    "cubes": [{"origin": [1, 2, 3], "size": [1, 1, 1], "pivot": [0, 2, 0], "rotation": [10, 20, 30], "uv": [0, 0]}],
                    "locators": {"anchor": {"offset": [0, 0, 0], "rotation": [10, 20, 30]}}}""");
        assertVector(-10, 20, -30, model.bones().get("bone").rotation());
        assertVector(-10, 20, -30, model.anchors().get("anchor").rotation());
        var cube = model.cubes().get("bone_cube");
        assertVector(-10, 20, -30, cube.rotation());
        assertVector(0, 1, 0, cube.position());
        assertVector(1, 0, 3, cube.offset());
    }
}
