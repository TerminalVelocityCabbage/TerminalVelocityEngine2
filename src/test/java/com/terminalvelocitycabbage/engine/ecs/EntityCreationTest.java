package com.terminalvelocitycabbage.engine.ecs;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EntityCreationTest {

    public static class FirstComponent implements Component {
        @Override public void setDefaults() { }
    }

    public static class SecondComponent implements Component {
        @Override public void setDefaults() { }
    }

    private final Manager manager = new Manager();

    EntityCreationTest() {
        manager.registerComponent(FirstComponent.class);
        manager.registerComponent(SecondComponent.class);
    }

    @Test
    void isFoundOnlyOnceComplete() {
        var id = UUID.randomUUID();
        var first = manager.getEntitiesWith(FirstComponent.class); //a query made before, which is kept in step
        var entity = manager.createEntity(id, null, created -> {
            created.addComponent(FirstComponent.class);
            assertTrue(first.isEmpty());
            assertTrue(manager.getEntitiesWith(FirstComponent.class, SecondComponent.class).isEmpty());
            assertNull(manager.getEntityWithID(id));
            created.addComponent(SecondComponent.class);
        });
        assertTrue(first.contains(entity));
        assertTrue(manager.getEntitiesWith(FirstComponent.class, SecondComponent.class).contains(entity));
        assertSame(entity, manager.getEntityWithID(id));
        manager.freeEntity(entity);
        assertTrue(first.isEmpty());
    }

    @Test
    void refusesAnIdInUseAndLeavesNothing() {
        var kept = manager.createEntity();
        assertThrows(IllegalArgumentException.class, () -> manager.createEntity(kept.getID(), null, created -> created.addComponent(FirstComponent.class)));
        assertTrue(manager.getEntitiesWith(FirstComponent.class).isEmpty());
        assertSame(kept, manager.getEntityWithID(kept.getID()));
    }
}
