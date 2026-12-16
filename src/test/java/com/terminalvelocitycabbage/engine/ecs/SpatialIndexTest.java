package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.templates.ecs.components.PositionComponent;
import com.terminalvelocitycabbage.templates.ecs.systems.SpatialIndexSystem;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class SpatialIndexTest {

    Manager manager;

    @BeforeEach
    void setUp() {
        manager = new Manager();
        manager.registerComponent(PositionComponent.class);
        manager.setSpatialIndexCellSize(4);
    }

    Entity at(float x, float y, float z) {
        var entity = manager.createEntity();
        entity.addComponent(PositionComponent.class).setPosition(x, y, z);
        return entity;
    }

    Set<Entity> within(float x, float y, float z, float radius) {
        Set<Entity> found = new HashSet<>();
        manager.forEachWithin(new Vector3f(x, y, z), radius, found::add);
        return found;
    }

    @Test
    void findsEntitiesWithinRadiusAcrossCellsAndNegativeCoordinates() {
        var origin = at(0, 0, 0);
        var near = at(-3, 1, 2);
        var edge = at(0, 0, -5);
        at(6, 0, 0);
        at(0, 100, 0);
        manager.updateSpatialIndex();

        assertEquals(Set.of(origin, near, edge), within(0, 0, 0, 5));
    }

    @Test
    void skipsEntitiesAnotherThreadIsStillBuilding() {
        //what a rebuild sees halfway through addComponent: listed as having a position, which isn't attached yet
        var building = manager.createEntity();
        manager.obtainComponent(PositionComponent.class, building);
        var built = at(0, 0, 0);
        manager.updateSpatialIndex();

        assertEquals(Set.of(built), within(0, 0, 0, 1));
    }

    @Test
    void usesCurrentPositionsAndSkipsFreedEntities() {
        var moved = at(0, 0, 0);
        var freed = at(1, 0, 0);
        manager.updateSpatialIndex();
        moved.getComponent(PositionComponent.class).setPosition(3, 0, 0);
        manager.freeEntity(freed);

        assertEquals(Set.of(), within(0, 0, 0, 2));
        assertEquals(Set.of(moved), within(3, 0, 0, 1));
    }

    @Test
    void checksEveryEntityBeforeTheFirstUpdate() {
        var entity = at(0, 0, 0);
        at(20, 0, 0);
        assertEquals(Set.of(entity), within(0, 0, 0, 10));
    }

    @Test
    void systemUpdatesTheIndex() {
        var entity = at(0, 0, 0);
        manager.createSystem(SpatialIndexSystem.class).update(manager, 0);
        entity.getComponent(PositionComponent.class).setPosition(100, 0, 0);

        assertTrue(within(100, 0, 0, 1).isEmpty()); //Still in its old cell until the next update
        manager.getSystem(SpatialIndexSystem.class).update(manager, 0);
        assertEquals(Set.of(entity), within(100, 0, 0, 1));
    }
}
