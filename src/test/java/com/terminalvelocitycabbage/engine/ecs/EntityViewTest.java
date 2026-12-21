package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.templates.ecs.components.PositionComponent;
import com.terminalvelocitycabbage.templates.ecs.components.VelocityComponent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class EntityViewTest {

    static final Identifier VIEW = new Identifier("test", "entity_view", "near");

    Manager manager;
    EntityView view;

    // Records the entities it visits, through forEachWith so narrowing applies
    static class Visiting extends System {
        final Set<Entity> visited = new HashSet<>();

        @Override
        public void update(Manager manager, float deltaTime) {
            visited.clear();
            forEachWith(manager, visited::add, PositionComponent.class, VelocityComponent.class);
        }
    }

    @BeforeEach
    void setUp() {
        manager = new Manager();
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        view = manager.createView(VIEW, PositionComponent.class);
    }

    Entity at(float x) {
        var entity = manager.createEntity();
        entity.addComponent(PositionComponent.class).setPosition(x, 0, 0);
        return entity;
    }

    @Test
    void fillsFromItsQueryAndNarrows() {
        var near = at(1);
        var far = at(100);
        manager.createEntity(); // no position, so never in the view

        view.fill();
        Set<Entity> filled = new HashSet<>();
        view.forEach(filled::add);
        assertEquals(Set.of(near, far), filled);
        view.removeIf(entity -> entity.getComponent(PositionComponent.class).getPosition().x > 10);
        assertTrue(view.contains(near));
        assertFalse(view.contains(far));
        assertSame(view, manager.getView(VIEW));
    }

    @Test
    void addsOnlyEntitiesMatchingItsQuery() {
        var positioned = at(0);
        var bare = manager.createEntity();

        view.add(positioned);
        view.add(bare);
        assertEquals(1, view.size());
        assertTrue(view.contains(positioned));
    }

    @Test
    void dropsEntitiesThatLoseAQueriedComponentOrAreFreed() {
        var stripped = at(0);
        var freed = at(1);
        var kept = at(2);
        view.fill();

        stripped.removeComponent(PositionComponent.class);
        manager.freeEntity(freed);
        assertEquals(1, view.size());
        assertTrue(view.contains(kept));
    }

    @Test
    void narrowedSystemVisitsOnlyViewEntitiesMatchingItsOwnQuery() {
        var moving = at(0);
        moving.addComponent(VelocityComponent.class);
        var still = at(1); // in the view, but without the system's velocity
        var elsewhere = at(2);
        elsewhere.addComponent(VelocityComponent.class); // matches the system, but isn't in the view
        var system = new Visiting();

        system.update(manager, 0);
        assertEquals(Set.of(moving, elsewhere), system.visited);

        view.add(moving);
        view.add(still);
        system.narrowTo(view);
        system.update(manager, 0);
        assertEquals(Set.of(moving), system.visited);
    }
}
