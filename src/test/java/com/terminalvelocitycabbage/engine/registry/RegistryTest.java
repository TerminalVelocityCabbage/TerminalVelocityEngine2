package com.terminalvelocitycabbage.engine.registry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RegistryTest {

    private static final Identifier STONE = id("game", "stone"), DIRT = id("game", "dirt"), OTHER_STONE = id("mod", "stone");

    private record Block(Identifier getIdentifier) implements Identifiable {}

    private static Identifier id(String namespace, String name) {
        return new Identifier(namespace, "block", name);
    }

    @Test
    void keepsItemsInTheOrderTheyWereRegistered() {
        var registry = new Registry<String>();
        assertEquals(STONE, registry.register(STONE, "stone"));
        assertEquals("dirt", registry.getAndRegister(DIRT, "dirt").getElement());
        registry.register(OTHER_STONE, "other");

        assertEquals("stone", registry.get(id("game", "stone")));
        assertNull(registry.get(id("game", "sand")));
        assertFalse(registry.contains(id("game", "sand")));
        assertEquals(List.of("stone", "dirt", "other"), List.copyOf(registry.getRegistryContents().values()));
        assertEquals(Set.of(STONE, DIRT), registry.getIdentifiersWithNamespace("game"));
        assertEquals(Set.of(STONE, OTHER_STONE), registry.getIdentifiersWithName("stone"));
    }

    @Test
    void theFirstOfTwoItemsStaysUnlessReplaced() {
        var registry = new Registry<String>();
        registry.register(STONE, "first");
        assertNull(registry.register(STONE, "second"));
        assertEquals("first", registry.getAndRegister(STONE, "second").getElement());
        assertEquals("first", registry.get(STONE));

        assertEquals(STONE, registry.register(STONE, "second", true));
        assertEquals("second", registry.get(STONE));
        assertEquals("third", registry.replace(STONE, "third").getElement());
        assertEquals("third", registry.get(STONE));
        assertNull(registry.replace(DIRT, "dirt"));
        assertFalse(registry.contains(DIRT));
    }

    @Test
    void identifiableItemsNeedNoIdentifier() {
        var blocks = new Registry<Block>();
        var stone = new Block(STONE);
        assertEquals(STONE, blocks.register(stone));
        assertSame(stone, blocks.get(STONE));
        assertNull(new Registry<String>().register("stone"));
    }

    @Test
    void aLockedRegistryTakesNothingMore() {
        var registry = new Registry<String>();
        registry.register(STONE, "stone");
        registry.lock();

        var refused = assertThrows(IllegalStateException.class, () -> registry.register(DIRT, "dirt"));
        assertTrue(refused.getMessage().contains(DIRT.toString()), refused.getMessage());
        assertThrows(IllegalStateException.class, () -> registry.getAndRegister(DIRT, "dirt"));
        assertThrows(IllegalStateException.class, () -> registry.replace(STONE, "other"));
        assertThrows(IllegalStateException.class, () -> registry.register(STONE, "other", true));
        assertEquals(List.of("stone"), List.copyOf(registry.getRegistryContents().values()));
    }

    @Test
    void findsItemsByTag() {
        var registry = new TaggedRegistry<String>();
        registry.register(STONE, "stone", "hard", "natural");
        registry.register(DIRT, "dirt", "natural");

        assertEquals(Set.of("stone", "dirt"), Set.copyOf(registry.getTagged("natural").stream().map(RegistryPair::getElement).toList()));
        assertEquals(List.of(STONE), registry.getTagged("hard").stream().map(RegistryPair::getIdentifier).toList());
        assertTrue(registry.getTagged("soft").isEmpty());
    }

    @Test
    void prefersTheFirstNamespaceWithAnItem() {
        var registry = new PrioritizedRegistry<>("default");
        registry.getAndRegister(STONE, "stone");
        registry.getAndRegister(OTHER_STONE, "other");
        registry.getAndRegister(DIRT, "dirt");

        assertEquals("stone", registry.retrievePriority("stone")); //in the order the namespaces were first seen
        registry.setPriorities("mod", "game");
        assertEquals("other", registry.retrievePriority("stone"));
        assertEquals("dirt", registry.retrievePriority("dirt"));
        assertEquals("default", registry.retrievePriority("sand"));
    }
}
