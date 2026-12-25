package com.terminalvelocitycabbage.engine.util;

import com.terminalvelocitycabbage.engine.util.Easing.Direction;
import com.terminalvelocitycabbage.engine.util.Easing.Function;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class EasingTest {

    private static final float ERROR = 0.001f;

    @ParameterizedTest
    @EnumSource
    void startsAndEndsWhereAsked(Function function) {
        for (var direction : Direction.values()) {
            assertEquals(0, Easing.ease(direction, function, 0), ERROR, direction.getName());
            assertEquals(1, Easing.ease(direction, function, 1), ERROR, direction.getName());
            assertEquals(-4, Easing.lerp(-4, 6, 0, direction, function), ERROR * 10);
            assertEquals(6, Easing.lerp(-4, 6, 1, direction, function), ERROR * 10);
        }
    }

    //Easing out is easing in played backwards
    @ParameterizedTest
    @EnumSource
    void outMirrorsIn(Function function) {
        for (float progress = 0.05f; progress < 1; progress += 0.1f) {
            assertEquals(1 - Easing.easeIn(function, 1 - progress), Easing.easeOut(function, progress), ERROR, "at " + progress);
        }
    }

    //Easing in and out does each in half the time and over half the distance. Elastic is left out as it swings slower there
    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = {"ELASTIC", "BACK", "STEP"})
    void inOutJoinsTheTwo(Function function) {
        for (float progress = 0.05f; progress < 0.5f; progress += 0.1f) {
            assertEquals(Easing.easeIn(function, progress * 2) / 2, Easing.easeInOut(function, progress), ERROR, "at " + progress);
            assertEquals(0.5f + Easing.easeOut(function, progress * 2) / 2, Easing.easeInOut(function, 0.5f + progress), ERROR, "at " + (0.5f + progress));
        }
    }

    @ParameterizedTest
    @EnumSource
    void isFoundByName(Function function) {
        assertEquals(function, Function.fromString(function.getName()));
        for (var direction : Direction.values()) assertEquals(direction, Direction.fromString(direction.getName()));
        assertThrows(IllegalArgumentException.class, () -> Function.fromString("wobble"));
        assertThrows(IllegalArgumentException.class, () -> Direction.fromString("sideways"));
    }
}
