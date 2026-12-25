package com.terminalvelocitycabbage.engine.util;

import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UtilTest {

    private static void assertColor(float r, float g, float b, float a, Color color) {
        assertArrayEquals(new float[] {r, g, b, a}, new float[] {color.r(), color.g(), color.b(), color.a()}, 0.0001f);
    }

    @Test
    void colorsParseHex() {
        assertColor(1, 128 / 255f, 0, 1, Color.ofHex("#ff8000"));
        assertColor(1, 136 / 255f, 0, 1, Color.ofHex("#F80"));
        assertColor(1, 128 / 255f, 0, 0, new Color(255, 128, 0, 0));
        assertThrows(RuntimeException.class, () -> Color.ofHex("#ff80"));
        assertThrows(RuntimeException.class, () -> Color.ofHex("red"));
    }

    @Test
    void lerps() {
        assertEquals(2.5f, MathUtils.lerp(2, 4, 0.25f));
        assertEquals(12.5f, MathUtils.lerp2d(0, 10, 4, 20, 1)); //a quarter of the way from (0, 10) to (4, 20)
    }

    @Test
    void knowsPowersOfTwo() {
        Set<Integer> powers = new HashSet<>();
        for (int n = -8; n <= 64; n++) if (MathUtils.isPowerOfTwo(n)) powers.add(n);
        assertEquals(Set.of(1, 2, 4, 8, 16, 32, 64), powers);
    }

    @Test
    void squarestDimensionsHoldTheArea() {
        assertEquals(new Vector2i(4, 4), MathUtils.findMostSquareDimensions(16));
        assertEquals(new Vector2i(3, 4), MathUtils.findMostSquareDimensions(12));
        assertEquals(new Vector2i(2, 3), MathUtils.findMostSquareDimensions(5));
        for (int area = 1; area <= 200; area++) {
            var size = MathUtils.findMostSquareDimensions(area);
            assertTrue(size.x * size.y >= area && size.x * size.y < area + size.x, area + " in " + size);
        }
    }

    @Test
    void searchPutsTheBestMatchFirst() {
        assertEquals(List.of("stone", "dust", "cobblestone"), FuzzySearch.rank("st", List.of("cobblestone", "grass", "dust", "stone")));
        assertEquals(-1, FuzzySearch.score("ts", "stone")); //out of order
        assertEquals(FuzzySearch.score("stone", "stone"), FuzzySearch.score("STONE", "Stone"));
        assertTrue(FuzzySearch.score("s", "red_stone") > FuzzySearch.score("s", "redstone")); //starts a word
        assertEquals(List.of("a", "b"), FuzzySearch.rank("", List.of("b", "a")));
    }

    @Test
    void findsTextBetweenDelimiters() {
        assertEquals("b", StringUtils.getStringBetween("a [b] c]", "[", "]"));
        assertEquals("", StringUtils.getStringBetween("<<>>", "<<", ">>"));
        assertNull(StringUtils.getStringBetween("a b] c", "[", "]"));
        assertNull(StringUtils.getStringBetween("]a [b", "[", "]"));
        assertEquals("b", StringUtils.getStringBetween("a \"b\" c", "\"", "\""));
        assertNull(StringUtils.getStringBetween("a \"b", "\"", "\""));
    }

    @Test
    void mapsHoldValuesOfTheirKeysType() {
        var name = new HeterogeneousMap.Key<>("name", String.class);
        var size = new HeterogeneousMap.Key<>("size", Integer.class);
        var map = new HeterogeneousMap();
        assertNull(map.get(name));
        map.set(name, "small");
        map.set(size, 1);

        var changes = new HeterogeneousMap();
        changes.set(new HeterogeneousMap.Key<>("size", Integer.class), 2); //equal to the other key
        map.addAll(changes);
        assertEquals("small", map.get(name));
        assertEquals(2, map.get(size));
    }

    @Test
    void flatIndicesLeadBackToTheirCoordinates() {
        var array = new Flat3DArrayIndexWithLookup(4);
        Set<Integer> indices = new HashSet<>();
        for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) {
            int index = array.to1DIndex(x, y, z);
            assertTrue(index >= 0 && index < 64 && indices.add(index));
            assertEquals(new Vector3i(x, y, z), array.to3DCoordinates(index));
        }
    }

    @Test
    void combinesArraysInOrder() {
        assertArrayEquals(new float[] {1, 2, 3}, ArrayUtils.combineFloatArrays(List.of(new float[] {1, 2}, new float[0], new float[] {3})));
        assertEquals(0, ArrayUtils.combineFloatArrays(List.of()).length);
    }

    @Test
    void readsVectorsFromConfigs() {
        assertEquals(new Vector3f(1, 2.5f, 3), ConfigUtils.parseVector3f(List.of(1, 2.5, 3L)));
        assertEquals(new Vector3i(1, 2, 3), ConfigUtils.parseVector3i(List.of(1, 2.9, 3)));
        assertEquals(new Vector2i(1, 2), ConfigUtils.parseVector2i(List.of(1, 2)));
        assertEquals(new Vector3f(), ConfigUtils.parseVector3f(List.of(1, 2)));
        assertEquals(new Vector2i(), ConfigUtils.parseVector2i(null));
    }

    @Test
    void transformationsFollowTheirChanges() {
        var transformation = new Transformation().setPosition(1, 2, 3).setScale(2);
        assertEquals(new Vector3f(3, 4, 5), transformation.getTransformationMatrix().transformPosition(new Vector3f(1, 1, 1)));

        var copy = transformation.clone();
        transformation.translate(1, 0, 0);
        assertEquals(new Vector3f(2, 2, 3), transformation.getTransformationMatrix().transformPosition(new Vector3f()));
        assertEquals(new Vector3f(1, 2, 3), copy.getTransformationMatrix().transformPosition(new Vector3f()));
        assertEquals(new Vector3f(2), copy.getScale());
    }
}
