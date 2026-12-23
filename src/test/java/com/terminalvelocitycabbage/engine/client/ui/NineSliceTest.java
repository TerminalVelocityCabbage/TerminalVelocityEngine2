package com.terminalvelocitycabbage.engine.client.ui;

import com.terminalvelocitycabbage.engine.client.ui.data.NineSlice;
import com.terminalvelocitycabbage.engine.client.ui.data.NineSlice.Patch;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NineSliceTest {

    private static List<Patch> patches(NineSlice slice, float width, float height) {
        List<Patch> patches = new ArrayList<>();
        slice.forEachPatch(16, 16, width, height, patches::add);
        return patches;
    }

    private static double area(List<Patch> patches) {
        return patches.stream().mapToDouble(patch -> patch.width() * patch.height()).sum();
    }

    @Test
    void stretchedKeepsCornersAndCoversTheElement() {
        var patches = patches(new NineSlice(4, 4, 4, 4, false), 100, 50);
        assertEquals(9, patches.size());
        assertEquals(new Patch(0, 0, 4, 4, 0, 0, 4, 4), patches.getFirst());
        assertEquals(new Patch(12, 12, 4, 4, 96, 46, 4, 4), patches.getLast());
        assertEquals(5000, area(patches), 1e-3);
    }

    @Test
    void tiledKeepsPixelsSquareAndCutsTheLastRepeat() {
        var patches = patches(new NineSlice(4, 4, 4, 4, true), 30, 16); // a middle of 22 in repeats of 8, 8 and 6
        assertEquals(5 * 3, patches.size());
        assertEquals(480, area(patches), 1e-3);
        for (var patch : patches) {
            assertEquals(patch.sourceWidth(), patch.width());
            assertEquals(patch.sourceHeight(), patch.height());
        }
    }

    @Test
    void elementsSmallerThanTheCornersStayCovered() {
        assertEquals(24, area(patches(new NineSlice(4, 4, 4, 4, true), 6, 4)), 1e-3);
    }
}
