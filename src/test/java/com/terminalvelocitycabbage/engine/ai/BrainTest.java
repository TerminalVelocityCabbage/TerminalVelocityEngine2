package com.terminalvelocitycabbage.engine.ai;

import com.terminalvelocitycabbage.engine.ecs.Entity;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.templates.ai.behaviors.CustomBehavior;
import com.terminalvelocitycabbage.templates.ai.behaviors.FirstApplicable;
import com.terminalvelocitycabbage.templates.ai.behaviors.Idle;
import com.terminalvelocitycabbage.templates.ai.behaviors.Sequential;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class BrainTest {

    private static final MemoryType<String> TARGET = MemoryType.of("test", "target");
    private static final MemoryType<Set<Entity>> SEEN = MemoryType.entities("test", "seen");
    private static final Activity FIGHT = Activity.of("test", "fight");

    private final Entity entity = new Manager().createEntity();

    // Counts its runs; requires TARGET when asked to
    private static class Counting extends Behavior<Counting> {
        int starts, stops;

        Counting(boolean needsTarget) {
            if (needsTarget) requires(TARGET);
        }

        @Override
        protected void start(Entity entity, Brain brain) {
            starts++;
        }

        @Override
        protected void stop(Entity entity, Brain brain) {
            stops++;
        }
    }

    // Writes the brain's tick into TARGET on each scan
    private static class TickSensor extends Sensor<TickSensor> {
        TickSensor() {
            super(TARGET);
        }

        @Override
        protected void scan(Entity entity, Brain brain) {
            brain.setMemory(TARGET, "scanned at " + brain.getTicks());
        }
    }

    @Test
    void entityMemoriesDropFreedEntities() {
        var manager = entity.getManager();
        manager.registerRelationshipType(SEEN.relationship());
        var other = manager.createEntity();
        var brain = Brain.builder().build();
        brain.tick(entity);
        brain.setMemory(SEEN, Set.of(other));
        assertEquals(Set.of(other), brain.getMemory(SEEN));
        assertEquals(Set.of(entity), manager.getAllEntitiesThat(SEEN.relationship(), other));
        manager.freeEntity(other);
        assertFalse(brain.hasMemory(SEEN));
    }

    @Test
    void forgettingAnEntityMemoryRemovesItsRelationships() {
        var manager = entity.getManager();
        manager.registerRelationshipType(SEEN.relationship());
        var other = manager.createEntity();
        var brain = Brain.builder().build();
        brain.tick(entity);
        brain.setMemory(SEEN, Set.of(other), 1);
        brain.tick(entity);
        assertFalse(brain.hasMemory(SEEN));
        assertTrue(manager.getAllEntitiesThat(SEEN.relationship(), other).isEmpty());
    }

    @Test
    void memoriesExpireAfterTheirTicks() {
        var brain = Brain.builder().build();
        brain.setMemory(TARGET, "a", 2);
        brain.tick(entity);
        assertEquals("a", brain.getMemory(TARGET));
        brain.tick(entity);
        assertFalse(brain.hasMemory(TARGET));
    }

    @Test
    void behaviorsStartOnlyWhenTheirMemoriesArePresent() {
        var behavior = new Counting(true);
        var brain = Brain.builder().core(behavior).build();
        brain.tick(entity);
        assertEquals(0, behavior.starts);
        brain.setMemory(TARGET, "a");
        brain.tick(entity);
        assertEquals(1, behavior.starts);
        assertEquals(1, behavior.stops); // doesn't override shouldKeepRunning, so it stops the tick it started
    }

    @Test
    void cooldownDelaysTheNextStart() {
        var behavior = new Counting(false).cooldownFor(3);
        var brain = Brain.builder().core(behavior).build();
        for (int i = 0; i < 3; i++) brain.tick(entity); // stopped on tick 1, so blocked until tick 4
        assertEquals(1, behavior.starts);
        brain.tick(entity);
        assertEquals(2, behavior.starts);
    }

    @Test
    void activityWithItsMemoriesTakesOverFromIdle() {
        var idle = new Idle().runFor(100);
        var fight = new Counting(false);
        var brain = Brain.builder()
                .idle(idle)
                .activity(ActivityGroup.of(FIGHT, fight).requires(TARGET).clearsWhenStopped(TARGET))
                .build();
        brain.tick(entity);
        assertTrue(idle.isRunning());
        assertEquals(Activity.IDLE, brain.getActivity());
        brain.setMemory(TARGET, "a");
        brain.tick(entity); // idle still ticks this tick, then the brain switches
        assertEquals(FIGHT, brain.getActivity());
        assertFalse(idle.isRunning());
        brain.tick(entity);
        assertEquals(1, fight.starts);
        brain.clearMemory(TARGET);
        brain.tick(entity);
        assertEquals(Activity.IDLE, brain.getActivity());
    }

    @Test
    void firstApplicableRunsTheFirstChildThatCanStart() {
        var needsTarget = new Counting(true);
        var fallback = new Idle().runFor(5);
        var group = new FirstApplicable(needsTarget, fallback);
        var brain = Brain.builder().core(group).build();
        brain.tick(entity);
        assertEquals(0, needsTarget.starts);
        assertTrue(fallback.isRunning());
        assertTrue(group.describe().endsWith("Idle"));
    }

    @Test
    void sequentialRunsChildrenInOrder() {
        var order = new ArrayList<String>();
        var brain = Brain.builder().core(new Sequential(
                new CustomBehavior((e, b) -> order.add("first")),
                new Idle().runFor(2).whenStarting(e -> order.add("wait")),
                new CustomBehavior((e, b) -> order.add("last")))).build();
        for (int i = 0; i < 5; i++) brain.tick(entity);
        assertEquals(List.of("first", "wait", "last"), order.subList(0, 3));
    }

    @Test
    void sensorsScanAtTheirRate() {
        var brain = Brain.builder().sensors(new TickSensor().scanRate(1)).build();
        brain.tick(entity);
        assertEquals("scanned at 1", brain.getMemory(TARGET));
        assertEquals(List.of("TickSensor (scans in 1t) -> target"), brain.debugInfo().sensors());
    }
}
