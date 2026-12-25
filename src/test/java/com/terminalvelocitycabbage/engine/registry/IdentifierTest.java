package com.terminalvelocitycabbage.engine.registry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IdentifierTest {

    private static final Identifier STONE = new Identifier("game", "block", "stone");

    @Test
    void readsWhatItWrites() {
        assertEquals("game:block:stone", STONE.toString());
        assertEquals(STONE, Identifier.fromString(STONE.toString()));
    }

    @Test
    void fillsInAMissingType() {
        assertEquals(STONE, Identifier.fromString("game:stone", "block"));
        assertEquals(STONE, Identifier.fromString("game:block:stone", "item"));
    }

    @Test
    void validOnesHaveThreeParts() {
        assertTrue(Identifier.isValid("game:block:stone"));
        for (var invalid : List.of("", "stone", "game:stone", "game:block:stone:big", ":block:stone", "game::stone", "game:block:")) {
            assertFalse(Identifier.isValid(invalid), invalid);
        }
    }

    @Test
    void equalOnesShareAHash() {
        assertEquals(STONE.hashCode(), new Identifier("game", "block", "stone").hashCode());
        for (var other : List.of(new Identifier("mod", "block", "stone"), new Identifier("game", "item", "stone"), new Identifier("game", "block", "dirt"))) {
            assertNotEquals(STONE, other);
        }
    }
}
