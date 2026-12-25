package com.terminalvelocitycabbage.engine.pools;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PoolTest {

    public static class Item implements Poolable {

        private final List<String> calls = new ArrayList<>();

        @Override
        public void setDefaults() {
            calls.add("reset");
        }

        @Override
        public void cleanup() {
            calls.add("cleanup");
        }
    }

    @Test
    void reusesFreedObjects() {
        var pool = new ReflectionPool<>(Item.class);
        var item = pool.obtain();
        assertEquals(List.of("reset"), item.calls);
        pool.free(item);
        assertEquals(List.of("reset", "cleanup", "reset"), item.calls); //cleaned up while it still has what to clean up
        assertSame(item, pool.obtain());
        assertNotSame(item, pool.obtain());
    }

    @Test
    void keepsNoMoreThanItsMaximum() {
        var pool = new ReflectionPool<>(Item.class, 0, 1);
        Item first = pool.obtain(), second = pool.obtain();
        pool.free(first, second);
        assertEquals(List.of("reset", "cleanup", "reset"), second.calls); //even when there is no room for it
        assertSame(first, pool.obtain());
        assertNotSame(second, pool.obtain());
    }

    @Test
    void withoutRoomAlwaysCreates() {
        var pool = new ReflectionPool<>(Item.class, 0, 0);
        var item = pool.obtain();
        pool.free(item);
        assertEquals(List.of("reset", "cleanup"), item.calls);
        assertNotSame(item, pool.obtain());
    }

    @Test
    void startsFilledAndShrinks() {
        var created = new ArrayList<Item>();
        var pool = new TypePool<Item>(0) {
            @Override
            protected Item createObject() {
                created.add(new Item());
                return created.getLast();
            }
        };
        pool.fill(3);
        pool.shrink(5);
        pool.shrink(1);
        assertSame(created.getFirst(), pool.obtain());
        pool.obtain();
        assertEquals(4, created.size()); //the last had to be created

        assertNotNull(new ReflectionPool<>(Item.class, 2).obtain());
    }
}
