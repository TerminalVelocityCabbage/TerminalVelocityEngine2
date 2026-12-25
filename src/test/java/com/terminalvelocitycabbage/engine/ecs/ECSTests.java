package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.tvevents.EventBus;
import com.terminalvelocitycabbage.engine.graph.Routine;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.templates.events.RoutineSystemExecutionEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

public class ECSTests {

    Manager manager;
    
    private static final String TEST_NAMESPACE = "test";
    
    public static class PositionComponent implements Component {

        Vector3f position;

        @Override
        public void setDefaults() {
            position = new Vector3f();
        }

        public Vector3f getPosition() {
            return position;
        }

        public void setPosition(Vector3f position) {
            this.position = position;
        }
    }

    public static class VelocityComponent implements Component {

        Vector3f position;

        @Override
        public void setDefaults() {
            position = new Vector3f();
        }

        public Vector3f getVelocity() {
            return position;
        }

        public void setVelocity(Vector3f position) {
            this.position = position;
        }
    }

    public static class BadComponent implements Component {

        @Override
        public void setDefaults() { }
    }

    //Keeps its data every way a component may
    public static class VariedComponent implements Component {

        public int shown;
        private int hidden;
        private float[] array;
        private Vector3f replaced;
        private final Vector3f vector = new Vector3f();
        private final Matrix4f matrix = new Matrix4f();
        private final Map<String, Integer> map = new HashMap<>();
        private final List<String> list = new ArrayList<>();
        private Identifier identifier;
        private transient Object own; //what each entity needs one of its own of

        @Override
        public void setDefaults() {
            shown = hidden = 0;
            array = new float[0];
            replaced = null;
            vector.zero();
            matrix.identity();
            map.clear();
            list.clear();
            identifier = null;
            own = null;
        }
    }

    public static class MoveEntitySystem extends System {

        @Override
        public void update(Manager manager, float deltaTime) {
            manager.getEntitiesWith(PositionComponent.class).forEach(entity -> {
                entity.getComponent(PositionComponent.class).getPosition().x += deltaTime;
            });
        }
    }

    //Along another axis, so that it can run at the same time as MoveEntitySystem
    public static class MoveEntitySystem2 extends System {

        @Override
        public void update(Manager manager, float deltaTime) {
            for (int i = 0; i < 10000; i++) {
                manager.getEntitiesWith(PositionComponent.class).forEach(entity -> {
                    entity.getComponent(PositionComponent.class).getPosition().y += 2 * deltaTime;
                });
            }
        }
    }

    @BeforeEach
    void setup() {
        manager = new Manager();
    }

    @AfterEach
    void reset() {
        manager = null;
    }

    @Test
    void createRemoveEntity() {
        var entity = manager.createEntity();
        manager.freeEntity(entity);
        assertFalse(manager.getEntities().contains(entity));
    }

    @Test
    void addComponent() {
        manager.registerComponent(PositionComponent.class);
        var entity = manager.createEntity();
        entity.addComponent(PositionComponent.class);
        assertNotNull(entity.getComponent(PositionComponent.class));
    }

    @Test
    void removeComponent() {
        manager.registerComponent(PositionComponent.class);
        var entity = manager.createEntity();
        entity.addComponent(PositionComponent.class);
        entity.removeComponent(PositionComponent.class);
        assertNull(entity.getComponent(PositionComponent.class));
    }

    @Test
    void componentsAreReusedLikeNew() {
        manager.registerComponent(VariedComponent.class);
        var first = manager.createEntity();
        var component = first.addComponent(VariedComponent.class);
        component.hidden = 3;
        component.list.add("left behind");
        first.removeComponent(VariedComponent.class);

        var second = manager.createEntity();
        assertSame(component, second.addComponent(VariedComponent.class));
        assertEquals(0, component.hidden);
        assertTrue(component.list.isEmpty());
        assertEquals(Set.of(second), manager.getEntitiesWith(VariedComponent.class));

        //freeing one twice must not hand its component to two others
        manager.freeEntity(second);
        manager.freeEntity(second);
        assertNotSame(manager.createEntity().addComponent(VariedComponent.class), manager.createEntity().addComponent(VariedComponent.class));
    }

    @Test
    void threadsSpawnAndFreeAtOnce() throws Exception {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        Set<Entity> kept = ConcurrentHashMap.newKeySet();
        try (var threads = Executors.newFixedThreadPool(4)) {
            List<Future<?>> running = new ArrayList<>();
            for (int thread = 0; thread < 4; thread++) {
                running.add(threads.submit(() -> {
                    for (int i = 0; i < 2000; i++) {
                        var entity = manager.createEntity();
                        entity.addComponent(PositionComponent.class).getPosition().x = i;
                        entity.addComponent(VelocityComponent.class);
                        if (i == 1000) manager.getEntitiesWith(VelocityComponent.class, PositionComponent.class); //built while others spawn
                        assertEquals(i, entity.getComponent(PositionComponent.class).getPosition().x); //no other thread was given it
                        if (i % 10 == 0) kept.add(entity);
                        else manager.freeEntity(entity);
                    }
                }));
            }
            for (var thread : running) thread.get();
        }
        assertEquals(800, kept.size());
        assertEquals(kept, manager.getEntitiesWith(VelocityComponent.class, PositionComponent.class));
        assertEquals(kept, manager.getEntitiesWith(PositionComponent.class));
        Set<Component> components = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var entity : kept) assertTrue(components.add(entity.getComponent(PositionComponent.class))); //each has its own
    }

    @Test
    void freedEntitiesAreNotReused() {
        var freed = manager.createEntity();
        var id = freed.getID();
        manager.freeEntity(freed);
        assertNotSame(freed, manager.createEntity());
        assertEquals(id, freed.getID());
        assertNull(manager.getEntityWithID(id));
    }

    @Test
    void getEntitiesSingle() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);
        entity2.addComponent(PositionComponent.class);
        var entities = manager.getEntitiesWith(PositionComponent.class);
        assertEquals(2, entities.size());
    }

    @Test
    void getEntitiesMulti() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);
        entity2.addComponent(PositionComponent.class);
        var entities = manager.getEntitiesWith(PositionComponent.class, VelocityComponent.class);
        assertEquals(1, entities.size());
    }

    @Test
    void removingAMissingComponentDoesNothing() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        var entity = manager.createEntity();
        entity.removeComponent(PositionComponent.class);
        assertTrue(entity.isEmpty());
        entity.addComponent(VelocityComponent.class);
        entity.removeComponent(PositionComponent.class);
        assertFalse(entity.isEmpty());
        entity.removeComponent(VelocityComponent.class);
        entity.removeComponent(VelocityComponent.class);
        assertTrue(entity.isEmpty());
        assertEquals(Set.of(), manager.getEntitiesWith(VelocityComponent.class));
    }

    @Test
    void queriesCannotBeChangedByTheirCallers() {
        manager.registerComponent(PositionComponent.class);
        var entity = manager.createEntity();
        entity.addComponent(PositionComponent.class);
        for (int i = 0; i < 2; i++) { //built, then cached
            var entities = manager.getEntitiesWith(PositionComponent.class);
            assertThrows(UnsupportedOperationException.class, entities::clear);
            assertThrows(UnsupportedOperationException.class, () -> entities.remove(entity));
            assertThrows(UnsupportedOperationException.class, () -> entities.add(entity));
        }
        assertEquals(Set.of(entity), manager.getEntitiesWith(PositionComponent.class));
    }

    @Test
    void queriesIgnoreTheOrderOfTheirComponents() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        var one = manager.getEntitiesWith(PositionComponent.class, VelocityComponent.class);
        var other = manager.getEntitiesWith(VelocityComponent.class, PositionComponent.class);
        var entity = manager.createEntity();
        entity.addComponent(PositionComponent.class);
        entity.addComponent(VelocityComponent.class);
        assertEquals(Set.of(entity), one);
        assertEquals(Set.of(entity), other);
        entity.free();
        assertEquals(Set.of(), one);
        assertEquals(Set.of(), other);
    }

    //Components come and go on other threads while systems run. A query lists an entity only while it has them, so a reader that
    //finds one missing was only overtaken: the entity is no longer listed either
    @Test
    void queriesOnlyListEntitiesWithTheirComponents() {
        manager.registerComponent(PositionComponent.class);
        var entities = manager.getEntitiesWith(PositionComponent.class);
        var done = new AtomicBoolean();
        var changing = CompletableFuture.runAsync(() -> {
            try {
                for (int round = 0; round < 1000; round++) {
                    List<Entity> changed = new ArrayList<>(); //new ones each round, so none is listed again
                    for (int i = 0; i < 100; i++) changed.add(manager.createEntity());
                    for (var entity : changed) entity.addComponent(PositionComponent.class);
                    for (int i = 0; i < 100; i++) {
                        if (i % 2 == 0) changed.get(i).removeComponent(PositionComponent.class);
                        else changed.get(i).removeAllComponents();
                    }
                }
            } finally {
                done.set(true);
            }
        });
        int listedWithout = 0;
        while (!done.get()) {
            for (var entity : entities) if (entity.getComponentUnsafe(PositionComponent.class) == null && entities.contains(entity)) listedWithout++;
        }
        changing.join();
        assertEquals(0, listedWithout);
        assertEquals(Set.of(), entities);
    }

    @Test
    void firstEntityOfAnEmptyQueryThrows() {
        manager.registerComponent(PositionComponent.class);
        assertThrows(NoSuchElementException.class, () -> manager.getFirstEntityWith(PositionComponent.class));
        assertThrows(RuntimeException.class, () -> manager.getEntitiesWith(VelocityComponent.class)); //never registered
    }

    //A cached query follows entities gaining and losing components, and being freed, without being rebuilt
    @Test
    void getEntitiesStaysCurrent() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        var entities = manager.getEntitiesWith(PositionComponent.class, VelocityComponent.class);
        assertEquals(0, entities.size());
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        assertEquals(0, entities.size());
        entity1.addComponent(VelocityComponent.class);
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);
        entity2.addComponent(PositionComponent.class);
        assertEquals(Set.of(entity1, entity2), manager.getEntitiesWith(PositionComponent.class, VelocityComponent.class));
        entity1.removeComponent(VelocityComponent.class);
        assertEquals(Set.of(entity2), entities);
        // freeing an entity while iterating the query it is in
        entities.forEach(Entity::free);
        assertEquals(0, entities.size());
    }

    @Test
    void getEntitiesFiltered() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        manager.registerComponent(BadComponent.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        entity1.addComponent(BadComponent.class);
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);
        entity2.addComponent(PositionComponent.class);
        var entities = manager.getEntitiesWith(PositionComponent.class);
        assertEquals(2, entities.size());
        ComponentFilter filter = ComponentFilter.builder().excludes(BadComponent.class).build();
        assertEquals(1, filter.filter(entities).size());
    }

    @Test
    void errorOnAddUnregisteredComponent() {
        var entity = manager.createEntity();
        assertThrows(RuntimeException.class, () -> entity.addComponent(PositionComponent.class));
    }

    @Test
    void getComponentDataAfterEntityQuery() {
        manager.registerComponent(PositionComponent.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        entity1.getComponent(PositionComponent.class).setPosition(new Vector3f(0, 1, 0));
        var entity = manager.getFirstEntityWith(PositionComponent.class);
        assertEquals(new Vector3f(0, 1, 0), entity.getComponent(PositionComponent.class).getPosition());
    }

    @Test
    void systemOperateOnEntity() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        manager.createSystem(MoveEntitySystem.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        //This entity should be ignored without exceptions
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);
        manager.getSystem(MoveEntitySystem.class).update(manager, 1);
        assertEquals(new Vector3f(1, 0, 0), entity1.getComponent(PositionComponent.class).getPosition());
    }

    @Test
    void getEntityByID() {
        var id = manager.createEntity().getID();
        assertNotNull(manager.getEntityWithID(id));
    }

    @Test
    void entitiesIdsUnique() {
        var id1 = manager.createEntity().getID();
        var id2 = manager.createEntity().getID();
        assertNotEquals(id1, id2);
    }

    //two entities with one id would both be found by queries, but only the last by its id, so the first could never be freed
    @Test
    void anIdBelongsToOneActiveEntity() {
        manager.registerComponent(PositionComponent.class);
        var id = UUID.randomUUID();
        var entity = manager.createEntity(id);
        entity.addComponent(PositionComponent.class);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> manager.createEntity(id)).getMessage().contains(id.toString()));
        assertSame(entity, manager.getEntityWithID(id));
        assertEquals(1, manager.getEntities().size());
        entity.free();
        assertNull(manager.getEntityWithID(id));
        assertNotNull(manager.createEntity(id)); //free again
    }

    @Test
    void testFreePersistentEntities() {
        manager.registerComponent(PositionComponent.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        var entity2 = manager.createEntity();
        entity2.addComponent(PositionComponent.class);
        entity2.setPersistent(true);
        assertEquals(2, manager.getEntities().size());
        manager.freeNonPersistentEntities();
        assertEquals(1, manager.getEntities().size());
        manager.freeEntity(entity2);
        assertEquals(0, manager.getEntities().size());
    }

    @Test
    void createEntityFromTemplate() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        var templateIdentifier = new Identifier(TEST_NAMESPACE, "template", "template");
        var entityTemplate = manager.createEntityTemplate(templateIdentifier, entity -> {
            entity.addComponent(PositionComponent.class);
            entity.getComponent(PositionComponent.class).setPosition(new Vector3f(0, 1, 0));
            entity.addComponent(VelocityComponent.class);
        });
        var entity1 = manager.createEntityFromTemplate(templateIdentifier);
        var entity2 = manager.createEntityFromTemplate(templateIdentifier);
        assertNotEquals(entity1, entity2);
        assertTrue(entity1.hasComponent(PositionComponent.class));
        assertTrue(entity1.hasComponent(VelocityComponent.class));
        assertTrue(entity2.hasComponent(PositionComponent.class));
        assertTrue(entity2.hasComponent(VelocityComponent.class));
        assertNotEquals(entity1.getComponent(PositionComponent.class), entity2.getComponent(PositionComponent.class));
        assertNotEquals(entity1.getComponent(PositionComponent.class), entity2.getComponent(PositionComponent.class));
        assertEquals(entity1.getComponent(PositionComponent.class).getPosition(), entity2.getComponent(PositionComponent.class).getPosition());
        assertEquals(entity1.getComponent(VelocityComponent.class).getVelocity(), entity2.getComponent(VelocityComponent.class).getVelocity());
    }

    @Test
    void createEntityFromAnotherEntity() {
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        entity1.getComponent(PositionComponent.class).setPosition(new Vector3f(0, 1, 0));
        entity1.addComponent(VelocityComponent.class);
        var entity2 = manager.duplicateEntity(entity1);
        assertNotEquals(entity1, entity2);
        assertTrue(entity2.hasComponent(PositionComponent.class));
        assertTrue(entity2.hasComponent(VelocityComponent.class));
        assertNotEquals(entity1.getComponent(PositionComponent.class), entity2.getComponent(PositionComponent.class));
        assertEquals(new Vector3f(0, 1, 0), entity2.getComponent(PositionComponent.class).getPosition());
        assertNotEquals(entity1.getID(), entity2.getID());
        assertSame(entity2, manager.getEntityWithID(entity2.getID()));
        assertEquals(Set.of(entity1, entity2), manager.getEntitiesWith(PositionComponent.class));
    }

    @Test
    void duplicatesHaveTheirOwnCopyOfEverything() {
        manager.registerComponent(VariedComponent.class);
        var entity = manager.createEntity();
        var original = entity.addComponent(VariedComponent.class);
        original.shown = 1;
        original.hidden = 2;
        original.array = new float[] {3, 4};
        original.replaced = new Vector3f(5);
        original.vector.set(6);
        original.matrix.translate(7, 8, 9);
        original.map.put("ten", 10);
        original.list.add("eleven");
        original.identifier = new Identifier(TEST_NAMESPACE, "thing", "twelve");
        original.own = new Object();

        var copy = manager.duplicateEntity(entity).getComponent(VariedComponent.class);
        for (int i = 0; i < 2; i++) {
            assertEquals(1, copy.shown);
            assertEquals(2, copy.hidden);
            assertArrayEquals(new float[] {3, 4}, copy.array);
            assertEquals(new Vector3f(5), copy.replaced);
            assertEquals(new Vector3f(6), copy.vector);
            assertEquals(new Matrix4f().translate(7, 8, 9), copy.matrix);
            assertEquals(Map.of("ten", 10), copy.map);
            assertEquals(List.of("eleven"), copy.list);
            assertEquals(new Identifier(TEST_NAMESPACE, "thing", "twelve"), copy.identifier);
            assertNull(copy.own);
            //then the original moves on, which must not show
            original.shown = original.hidden = 0;
            original.array[0] = 0;
            original.replaced.zero();
            original.vector.zero();
            original.matrix.identity();
            original.map.clear();
            original.list.clear();
        }
    }

    @Test
    void relationshipAddQuery() {
        manager.registerRelationshipType("hates");
        var entity1 = manager.createEntity();
        var entity2 = manager.createEntity();
        manager.addRelationship(entity1, "hates", entity2);
        var entitiesThatHateEntity2 = manager.getAllEntitiesThat("hates", entity2);
        assertEquals(entitiesThatHateEntity2.stream().findFirst().get(), entity1);
        var entitiesThatEntity1Hates = manager.getAllEntitiesThat(entity1, "hates");
        assertEquals(entitiesThatEntity1Hates.stream().findFirst().get(), entity2);
    }

    @Test
    void freeEntityClearsRelationships() {
        manager.registerRelationshipType("hates");
        var entity1 = manager.createEntity();
        var entity2 = manager.createEntity();
        manager.addRelationship(entity1, "hates", entity2);
        assertEquals(1, manager.getEntityRelationships().get("hates").size());
        assertEquals(1, manager.getInverseEntityRelationships().get("hates").size());
        manager.freeEntity(entity2);
        assertEquals(0, manager.getEntityRelationships().get("hates").get(entity1).size());
        assertNull(manager.getInverseEntityRelationships().get("hates").get(entity1));
    }

    @Test
    void freeingTheSubjectClearsItsRelationships() {
        manager.registerRelationshipType("hates");
        var entity1 = manager.createEntity();
        var entity2 = manager.createEntity();
        manager.addRelationship(entity1, "hates", entity2);
        manager.freeEntity(entity1);
        assertTrue(manager.getAllEntitiesThat("hates", entity2).isEmpty());
    }

    @Test
    void removingAMissingRelationshipDoesNothing() {
        manager.registerRelationshipType("hates");
        manager.removeRelationship(manager.createEntity(), "hates", manager.createEntity());
    }

    @Test
    void removeRelationship() {
        manager.registerRelationshipType("hates");
        var entity1 = manager.createEntity();
        var entity2 = manager.createEntity();
        manager.addRelationship(entity1, "hates", entity2);
        assertEquals(1, manager.getAllEntitiesThat(entity1, "hates").size());
        manager.removeRelationship(entity1, "hates", entity2);
        assertEquals(0, manager.getAllEntitiesThat(entity1, "hates").size());
    }

    @Test
    void emptyRelationshipQuery() {
        manager.registerRelationshipType("hates");
        var entity1 = manager.createEntity();
        assertEquals(0, manager.getAllEntitiesThat(entity1, "hates").size());
    }

    @Test
    void hasRelationship() {
        manager.registerRelationshipType("hates");
        var entity1 = manager.createEntity();
        var entity2 = manager.createEntity();
        manager.addRelationship(entity1, "hates", entity2);
        assertTrue(manager.entityHasRelationship(entity1, "hates", entity2));
        assertFalse(manager.entityHasRelationship(entity2, "hates", entity1));
    }

    @Test
    void testBasicSystemRoutineOperateOnEntity() {

        var dummyEventBus = new EventBus();
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        manager.createSystem(MoveEntitySystem.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        //This entity should be ignored without exceptions
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);

        //Create Routine
        var routine = Routine.builder(TEST_NAMESPACE, "testRoutine").addStep(new Identifier(TEST_NAMESPACE, "system", "testSystem1"), MoveEntitySystem.class).build();

        routine.update(manager, dummyEventBus, 10);

        assertEquals(new Vector3f(10, 0, 0), entity1.getComponent(PositionComponent.class).getPosition());

    }

    @Test
    void testMultiStepSystemRoutineOperateOnEntity() {

        var dummyEventBus = new EventBus();
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        manager.createSystem(MoveEntitySystem.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        //This entity should be ignored without exceptions
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);

        //Create Routine
        var routine = Routine.builder(TEST_NAMESPACE, "testRoutine")
                .addStep(new Identifier(TEST_NAMESPACE, "system", "testSystem1"), MoveEntitySystem.class)
                .addStep(new Identifier(TEST_NAMESPACE, "system", "testSystem2"), MoveEntitySystem.class)
                .build();

        routine.update(manager, dummyEventBus, 10);

        assertEquals(new Vector3f(20, 0, 0), entity1.getComponent(PositionComponent.class).getPosition());

    }

    @Test
    void testParallelStepSystemRoutineOperateOnEntity() {

        var dummyEventBus = new EventBus();
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        manager.createSystem(MoveEntitySystem.class);
        manager.createSystem(MoveEntitySystem2.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        //This entity should be ignored without exceptions
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);

        //Create Routine
        var routine = Routine.builder(TEST_NAMESPACE, "testRoutine")
                .addParallelStep(new Identifier(TEST_NAMESPACE, "system", "testSystem1"), MoveEntitySystem.class, MoveEntitySystem2.class)
                .build();

        routine.update(manager, dummyEventBus, 10);

        assertEquals(new Vector3f(10, 200000, 0), entity1.getComponent(PositionComponent.class).getPosition());

    }

    @Test
    void testParallelStepSystemRoutineOperateOnEntityOrdered() {

        var dummyEventBus = new EventBus();
        manager.registerComponent(PositionComponent.class);
        manager.registerComponent(VelocityComponent.class);
        manager.createSystem(MoveEntitySystem.class);
        manager.createSystem(MoveEntitySystem2.class);
        var entity1 = manager.createEntity();
        entity1.addComponent(PositionComponent.class);
        //This entity should be ignored without exceptions
        var entity2 = manager.createEntity();
        entity2.addComponent(VelocityComponent.class);

        List<String> executedSteps = new ArrayList<>();

        dummyEventBus.subscribe(RoutineSystemExecutionEvent.class).handle((event) -> {
            if (event.getIdentifier().equals(RoutineSystemExecutionEvent.post(new Identifier(TEST_NAMESPACE, "system", "testSystem0")))) {
                executedSteps.add("testSystem0");
                Log.info("testSystem0 post");
                assertEquals(new Vector3f(10, 0, 0), entity1.getComponent(PositionComponent.class).getPosition());
            }
            if (event.getIdentifier().equals(RoutineSystemExecutionEvent.post(new Identifier(TEST_NAMESPACE, "system", "testSystem1")))) {
                executedSteps.add("testSystem1");
                Log.info("testSystem1 post");
                assertEquals(new Vector3f(20, 200000, 0), entity1.getComponent(PositionComponent.class).getPosition());
            }
            if (event.getIdentifier().equals(RoutineSystemExecutionEvent.post(new Identifier(TEST_NAMESPACE, "system", "testSystem2")))) {
                executedSteps.add("testSystem2");
                Log.info("testSystem2 post");
                assertEquals(new Vector3f(30, 200000, 0), entity1.getComponent(PositionComponent.class).getPosition());
            }
        });

        //Create Routine
        var routine = Routine.builder(TEST_NAMESPACE, "testRoutine")
                .addStep(new Identifier(TEST_NAMESPACE, "system", "testSystem0"), MoveEntitySystem.class)
                .addParallelStep(new Identifier(TEST_NAMESPACE, "system", "testSystem1"), MoveEntitySystem.class, MoveEntitySystem2.class)
                .addStep(new Identifier(TEST_NAMESPACE, "system", "testSystem2"), MoveEntitySystem.class)
                .build();

        routine.update(manager, dummyEventBus, 10);

        assertEquals(executedSteps.get(0), "testSystem0");
        assertEquals(executedSteps.get(1), "testSystem1");
        assertEquals(executedSteps.get(2), "testSystem2");

        assertEquals(executedSteps.size(), 3);

    }
}
