package com.terminalvelocitycabbage.engine.client.renderer.model;

import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimation;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVModel;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVModel.TVModelCubeTextureMapping.TVModelFaceUV;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.Easing;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TVModelTest {

    private static TVModel read(String toml) {
        var config = TomlFormat.newConfig(LinkedHashMap::new);
        TomlFormat.instance().createParser().parse(toml, config, ParsingMode.REPLACE);
        return TVModel.of("test", config);
    }

    private static void fails(String message, String toml) {
        var thrown = assertThrows(IllegalArgumentException.class, () -> read(toml)).getMessage();
        assertTrue(thrown.startsWith(message), thrown);
    }

    private static Optional<TVModelFaceUV> uv(int u1, int v1, int u2, int v2) {
        return Optional.of(new TVModelFaceUV(new Vector2i(u1, v1), new Vector2i(u2, v2), 0));
    }

    @Test
    void variantsTakeOverFromTheirParentsAndTheModel() {
        var model = read("""
                texture = "test:red"
                texture_size = [64, 32]

                [variants]
                plain = {}
                blue = "test:blue"
                tailless = { parent = "blue", exclude_bones = ["tail"] }

                [bone.body]
                cube = { from = [0, 0, 0], to = [4, 4, 4] }

                [bone.tail]
                parent = "body"
                position = [0, 2, -4]
                anchors = { tip = [0, 0, -1] }
                """);
        assertEquals("plain", model.metadata().defaultVariant().name());
        assertEquals(new Vector2i(64, 32), model.metadata().textureLayers().get("default"));
        assertEquals(new Identifier("test", "texture", "red"), model.variants().get("plain").textures().get("default"));
        assertEquals(new Identifier("test", "texture", "blue"), model.variants().get("tailless").textures().get("default"));
        assertEquals(Set.of("tail"), model.variants().get("tailless").excludedBones());
        assertEquals(new Vector3f(4), model.bones().get("body").size()); // the box around its cubes
        assertEquals(Optional.of("tail"), model.anchors().get("tip").parent());
    }

    @Test
    void facesShowTheUsualLayoutUnlessTheySay() {
        var cubes = read("""
                texture = "test:red"
                cube = [
                    { from = [0, 0, 0], to = [3, 2, 1], uv = [8, 4] },
                    { from = [0, 0, 0], to = [3, 2, 1], uv = [8, 4], mirror = true, top = [0, 1], bottom = false },
                    { from = [0, 0, 0], to = [3, 2, 0] },
                ]
                """).cubes();
        var box = cubes.get("cube").textures();
        assertEquals(uv(8, 5, 9, 7), box.nxFace());
        assertEquals(uv(9, 5, 12, 7), box.pzFace());
        assertEquals(uv(12, 5, 13, 7), box.pxFace());
        assertEquals(uv(13, 5, 16, 7), box.nzFace());
        assertEquals(uv(9, 4, 12, 5), box.pyFace());
        assertEquals(uv(12, 4, 15, 5), box.nyFace());
        var mirrored = cubes.get("cube_2").textures();
        assertEquals(uv(9, 5, 8, 7), mirrored.pxFace());
        assertEquals(uv(0, 1, 3, 2), mirrored.pyFace());
        assertEquals(Optional.empty(), mirrored.nyFace());
        var plane = cubes.get("cube_3").textures();
        assertEquals(uv(0, 0, 3, 2), plane.pzFace());
        assertEquals(Optional.empty(), plane.pxFace());
    }

    // Around their middle unless they say, and drawn from whole pixels however large they are
    @Test
    void cubesTurnAndHaveAnySize() {
        var cubes = read("""
                texture = "test:red"
                cube = [
                    { from = [0, 0, 0], to = [3, 2, 1.5], rotation = [0, 45, 0] },
                    { name = "lid", from = [0, 0, 0], to = [3, 2, 1], grow = 0.5, rotation = [0, 45, 0], pivot = [0, 0, 1] },
                ]
                """).cubes();
        var turned = cubes.get("cube");
        assertEquals(new Vector3f(1.5f, 1, 0.75f), turned.position());
        assertEquals(new Vector3i(3, 2, 2), turned.size());
        assertEquals(new Vector3f(0, 0, -0.25f), turned.grow());
        assertEquals(new Vector3f(0, 0, 1), cubes.get("lid").position());
        assertEquals(new Vector3f(0.5f), cubes.get("lid").grow());
    }

    // For the game, which may know them
    @Test
    void whatTheEngineDoesntKnowIsATrait() {
        var model = read("""
                texture = "test:red"
                sway = true
                cube = { from = [0, 0, 0], to = [3, 2, 1], tint = true }
                """);
        assertEquals(true, model.traits().get("sway"));
        assertEquals(true, model.cubes().get("cube").traits().get("tint"));
    }

    @Test
    void saysWhatIsWrong() {
        fails("has no cube", "texture = \"test:red\"");
        fails("texture is missing", "cube = { from = [0, 0, 0], to = [1, 1, 1] }");
        fails("texture is \"red\", but has to start with the namespace", "texture = \"red\"\ncube = { from = [0, 0, 0], to = [1, 1, 1] }");
        fails("bone body: parent is \"bod\"", "texture = \"test:red\"\n[bone.body]\nparent = \"bod\"\ncube = { from = [0, 0, 0], to = [1, 1, 1] }");
        fails("bone body: cube number 2: to is missing", "texture = \"test:red\"\n[bone.body]\ncube = [{ from = [0, 0, 0], to = [1, 1, 1] }, { from = [0, 0, 0] }]");
        fails("cube number 1: texture is missing. The model has several", "cube = { from = [0, 0, 0], to = [1, 1, 1] }\n[textures]\na = \"test:a\"\nb = \"test:b\"");
        fails("variant blue has no texture for default", "cube = { from = [0, 0, 0], to = [1, 1, 1] }\n[variants]\nred = \"test:red\"\nblue = {}");
    }

    @Test
    void keyframesAreStraightUnlessTheySay() {
        var animation = TVAnimation.configOf(TomlFormat.instance().createParser().parse("""
                duration = 1.5
                looping = true

                [default.lid.rotation]
                "0" = [0, 0, 0]
                "0.5" = { to = [80, 0, 0], interpolation = ["in", "sin"] }
                """));
        assertEquals(1.5f, animation.metadata().duration());
        assertTrue(animation.metadata().looping());
        var frames = animation.layers().get("default").keyframes().get("lid").rotations();
        assertEquals(Easing.Function.LINEAR, frames.get(0f).function());
        assertEquals(Easing.Direction.IN, frames.get(0.5f).direction());
        assertEquals(new Vector3f(80, 0, 0), frames.get(0.5f).value());
    }
}
