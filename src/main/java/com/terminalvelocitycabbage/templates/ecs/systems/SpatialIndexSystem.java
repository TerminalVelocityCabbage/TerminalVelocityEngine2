package com.terminalvelocitycabbage.templates.ecs.systems;

import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.ecs.System;

/**
 * Rebuilds the manager's spatial index ({@link Manager#updateSpatialIndex}) on each update, so {@link Manager#forEachWithin}
 * checks only the cells around a point. Put it in a routine before the systems that query it.
 */
public class SpatialIndexSystem extends System {

    @Override
    public void update(Manager manager, float deltaTime) {
        manager.updateSpatialIndex();
    }
}
