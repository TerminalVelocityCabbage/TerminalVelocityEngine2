package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.templates.ecs.components.PositionComponent;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A manager's entities with a {@link PositionComponent} in a uniform 3D grid, behind {@link Manager#forEachWithin} and
 * {@link Manager#updateSpatialIndex}
 */
final class SpatialIndex {

    float cellSize = 16; //Close to the usual query radius: larger checks more entities, smaller more cells
    //Replaced whole by each rebuild, never changed after, so searches on other threads see one complete grid; null until built
    private volatile Map<Long, List<Entity>> cells;

    void rebuild(Manager manager) {
        Map<Long, List<Entity>> cells = new HashMap<>();
        for (var entity : manager.getEntitiesWith(PositionComponent.class)) {
            var component = entity.getComponentUnsafe(PositionComponent.class);
            if (component == null) continue; //Another thread is still adding it: indexed at the next rebuild
            var position = component.getPosition();
            cells.computeIfAbsent(key(cell(position.x), cell(position.y), cell(position.z)), _ -> new ArrayList<>()).add(entity);
        }
        this.cells = cells;
    }

    void forEachWithin(Manager manager, Vector3dc center, float radius, Consumer<Entity> action) {
        //Never built: every positioned entity is a candidate
        var cells = this.cells;
        if (cells == null) {
            for (var entity : manager.getEntitiesWith(PositionComponent.class)) test(manager, entity, center, radius, action);
            return;
        }
        int minX = cell(center.x() - radius), maxX = cell(center.x() + radius);
        int minY = cell(center.y() - radius), maxY = cell(center.y() + radius);
        int minZ = cell(center.z() - radius), maxZ = cell(center.z() + radius);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    var entities = cells.get(key(x, y, z));
                    if (entities != null) for (var entity : entities) test(manager, entity, center, radius, action);
                }
            }
        }
    }

    //Runs action if entity is still active and its current position is within radius of center
    private static void test(Manager manager, Entity entity, Vector3dc center, float radius, Consumer<Entity> action) {
        //Skips entities freed since the rebuild, which have no components and aren't active
        if (manager.getEntityWithID(entity.getID()) != entity || !entity.hasComponent(PositionComponent.class)) return;
        if (entity.getComponentUnsafe(PositionComponent.class).getPosition().distanceSquared(center) <= radius * radius) action.accept(entity);
    }

    private int cell(double coordinate) {
        return (int) Math.floor(coordinate / cellSize);
    }

    //21 bits per axis, two's complement, enough for a million cells either way of the origin
    private static long key(int x, int y, int z) {
        return ((long) (x & 0x1FFFFF) << 42) | ((long) (y & 0x1FFFFF) << 21) | (z & 0x1FFFFF);
    }
}
