package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.pools.MultiPool;
import com.terminalvelocitycabbage.engine.pools.ReflectionPool;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.engine.registry.RegistryPair;
import com.terminalvelocitycabbage.engine.util.ClassUtils;
import com.terminalvelocitycabbage.engine.util.touples.Pair;
import com.terminalvelocitycabbage.templates.ecs.components.PositionComponent;
import com.terminalvelocitycabbage.templates.ecs.systems.SpatialIndexSystem;
import org.joml.Vector3dc;

import javax.management.ReflectionException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The Manager is what any implementation should interact with to "manage" their entities components and systems.
 * This is where you register your systems, add your entities, and store your components.
 * Entities can be created, given components, queried and freed from several threads at once (e.g. world generation workers
 * spawning entities while systems run). Each entity is used by one thread at a time; queries may see an entity another thread
 * is still adding components to. Registering components, systems, templates and relationship types happens during init only.
 */
public class Manager {

    //The pool of free components
    MultiPool componentPool;
    //a map of all components and their entities, concurrent sets so any thread can add or remove an entity
    Map<Class<? extends Component>, Set<Entity>> activeComponents;

    //The pool of free entities
    ReflectionPool<Entity> entityPool;
    //The list of active entities
    Map<UUID, Entity> activeEntities;
    //The list of entity Templates
    Registry<Pair<Entity, EntityTemplateCreationCallback>> entityTemplates;

    //The list of systems that runs on this manager
    Map<Class<? extends System>, System> systems;

    //A cache of recent queries to the manager
    Map<List<Class<? extends Component>>, Set<Entity>> entityQueryCache;

    //Narrowed queries by identifier, kept subsets of their queries alongside the cache (see EntityView)
    final Map<Identifier, EntityView> views = new ConcurrentHashMap<>();

    //A list of components and their identifiers
    Map<String, Class<? extends Component>> componentNameToClassMap;

    //A list of systems and their identifiers
    Map<String, Class<? extends System>> systemNameToClassMap;

    //The identifiers serializable components are written under, both ways
    Map<Class<? extends SerializableComponent>, Identifier> serializedComponentIds;
    Map<Identifier, Class<? extends SerializableComponent>> serializedComponentClasses;

    //Positioned entities by grid cell, for forEachWithin
    final SpatialIndex spatialIndex = new SpatialIndex();

    //Stores entity relationships
    Map<String, Map<Entity, Set<Entity>>> entityRelationships;
    Map<String, Map<Entity, Set<Entity>>> inverseEntityRelationships;

    public Manager() {
        entityTemplates = new Registry<>();

        activeEntities = new ConcurrentHashMap<>();
        activeComponents = new ConcurrentHashMap<>();
        systems = new HashMap<>();

        componentPool = new MultiPool();
        entityPool = new ReflectionPool<>(Entity.class, 0);

        entityQueryCache = new ConcurrentHashMap<>();

        componentNameToClassMap = new HashMap<>();
        systemNameToClassMap = new HashMap<>();

        serializedComponentIds = new LinkedHashMap<>();
        serializedComponentClasses = new HashMap<>();

        entityRelationships = new ConcurrentHashMap<>();
        inverseEntityRelationships = new ConcurrentHashMap<>();
    }

    /**
     * Adds a component to the componentTypeSet
     *
     * @param componentType the class of the component you wish to add to the pool
     * @param <T>           The type of the component, must extend {@link Component}
     */
    public <T extends Component> void registerComponent(Class<T> componentType) {
        registerComponent(componentType, 0);
    }

    /**
     * Adds a component to the componentTypeSet
     * @param componentType the class of the component you wish to add to the pool
     * @param initialPoolSize The number of empty component to fill this pool with
     * @param <T> The type of the component, must extend {@link Component}
     */
    public <T extends Component> void registerComponent(Class<T> componentType, int initialPoolSize) {
        String stringId = componentType.getSimpleName().toLowerCase(Locale.ROOT).replace("component", "");
        componentNameToClassMap.put(stringId, componentType);
        componentPool.getPool(componentType, true, initialPoolSize);
        activeComponents.put(componentType, ConcurrentHashMap.newKeySet());
    }

    /**
     * Adds a component that is written with its entity by {@link #writeEntity} and read back by {@link #readEntity}
     * @param componentType the class of the component you wish to add to the pool
     * @param identifier what the component is written under, stable across versions so older saves still read
     * @param <T> The type of the component, must extend {@link SerializableComponent}
     */
    public <T extends SerializableComponent> void registerComponent(Class<T> componentType, Identifier identifier) {
        registerComponent(componentType);
        serializedComponentIds.put(componentType, identifier);
        serializedComponentClasses.put(identifier, componentType);
    }

    public Class<? extends Component> getComponentClass(String name) {
        return componentNameToClassMap.get(name);
    }

    /**
     * Gets a component of the type requested from the componentTypeSet
     * @param type the class of the component you wish to retrieve
     * @param <T> any component which extends {@link Component}
     * @return a component object from the componentTypeSet of the type requested.
     */
    public <T extends Component> T obtainComponent(Class<T> type, Entity obtainer) {
        if (!componentPool.hasType(type)) Log.crash("Could not retrieve pool of type " + type.getName() + " has this pool been added?", new RuntimeException("No pool exists of type " + type.getName()));
        var component = componentPool.obtain(type);
        activeComponents.get(type).add(obtainer);
        return component;
    }

    /**
     * Creates a template entity without adding it to the active entities, so you can create entities from this template
     * @param identifier The identifier of the entity template for use in creating future entities
     * @param callback A callback that gives you access to the entity to add components or whatever else this template needs
     * @return A registry pair of this entity and it's identifier
     */
    public RegistryPair<Pair<Entity, EntityTemplateCreationCallback>> createEntityTemplate(Identifier identifier, EntityTemplateCreationCallback callback) {
        return entityTemplates.getAndRegister(identifier, new Pair<>(new Entity(this), callback));
    }

    /**
     * @param identifier The entity template identifier
     * @return The entity with this template
     */
    private Pair<Entity, EntityTemplateCreationCallback> getTemplateEntity(Identifier identifier) {
        return entityTemplates.get(identifier);
    }

    /**
     * @param identifier The entity template identifier
     * @return Whether a template with this identifier was registered on this manager
     */
    public boolean hasEntityTemplate(Identifier identifier) {
        return getTemplateEntity(identifier) != null;
    }

    /**
     * creates a new entity and adds it to the active entities list for modification later
     *
     * @return the newly created entity
     */
    public Entity createEntity() {
        return createEntity(UUID.randomUUID());
    }

    /**
     * creates a new entity with a given id, e.g. one another side or a save file already gave it, so both refer to it the same way
     *
     * @param id the id of the new entity, which no active entity of this manager may already have
     * @return the newly created entity
     */
    public Entity createEntity(UUID id) {
        Entity entity = entityPool.obtain();
        entity.setManager(this);
        entity.setID(id);
        entity.template = null; // pooled entities keep their last one
        activeEntities.put(entity.getID(), entity);
        return entity;
    }

    /**
     * creates a new entity and adds it to the active entities list for modification later
     *
     * @return the newly created entity
     */
    public Entity duplicateEntity(Entity template) {
        Entity entity = entityPool.obtain();
        entity.setManager(this);
        entity.copyFrom(template);
        entity.template = template.template;
        entity.setID(UUID.randomUUID());
        activeEntities.put(entity.getID(), entity);
        return entity;
    }

    /**
     * creates a new entity and adds it to the active entities list for modification later
     *
     * @return the newly created entity
     */
    public Entity createEntityFromTemplate(Identifier template) {
        return createEntityFromTemplate(template, UUID.randomUUID());
    }

    /**
     * creates a new entity with a given id from a template, see {@link #createEntity(UUID)}
     *
     * @return the newly created entity
     */
    public Entity createEntityFromTemplate(Identifier template, UUID id) {
        var entity = createEntity(id);
        var templateEntityPair = getTemplateEntity(template);
        if (templateEntityPair == null) {
            Log.crash("Could not find entity template: " + template);
        }
        templateEntityPair.getValue1().copyComponents(entity);
        entity.template = template;
        return entity;
    }

    /**
     * Writes an entity's id, template and serializable components (those registered with an identifier), for
     * {@link #readEntity} to rebuild on this or another manager. Its other components are left out: they come from its
     * template, or whatever the game adds after reading
     *
     * @param entity the entity to write, by the thread that uses it
     * @param out the stream to write to
     */
    public void writeEntity(Entity entity, DataOutput out) throws IOException {
        out.writeLong(entity.getID().getMostSignificantBits());
        out.writeLong(entity.getID().getLeastSignificantBits());
        out.writeBoolean(entity.template != null);
        if (entity.template != null) out.writeUTF(entity.template.toString());
        List<Class<? extends SerializableComponent>> written = new ArrayList<>();
        for (var type : serializedComponentIds.keySet()) if (entity.hasComponent(type)) written.add(type);
        out.writeInt(written.size());
        for (var type : written) {
            //each one length-prefixed, so a reader without its type registered can skip it
            var bytes = new ByteArrayOutputStream();
            entity.getComponentUnsafe(type).write(new DataOutputStream(bytes));
            out.writeUTF(serializedComponentIds.get(type).toString());
            out.writeInt(bytes.size());
            out.write(bytes.toByteArray());
        }
    }

    /**
     * Reads what {@link #writeEntity} wrote. A new entity is created from its template when this manager registered it, then
     * given its written components, overriding the template's. An entity with its id already active is updated in place instead,
     * so a newer copy refreshes it. Components whose identifier isn't registered here are skipped
     *
     * @param in the stream to read from
     * @return the created or updated entity
     */
    public Entity readEntity(DataInput in) throws IOException {
        var id = new UUID(in.readLong(), in.readLong());
        var template = in.readBoolean() ? Identifier.fromString(in.readUTF()) : null;
        var entity = getEntityWithID(id);
        if (entity == null) {
            entity = template != null && hasEntityTemplate(template) ? createEntityFromTemplate(template, id) : createEntity(id);
            entity.template = template; // kept even when unregistered here, so writing it again doesn't lose it
        }
        for (int i = in.readInt(); i > 0; i--) {
            var type = serializedComponentClasses.get(Identifier.fromString(in.readUTF()));
            var bytes = new byte[in.readInt()];
            in.readFully(bytes);
            if (type == null) continue;
            var component = entity.hasComponent(type) ? entity.getComponentUnsafe(type) : entity.addComponent(type);
            component.read(new DataInputStream(new ByteArrayInputStream(bytes)));
        }
        return entity;
    }

    /**
     * @return the list of active entities on this manager
     */
    public Collection<Entity> getEntities() {
        return activeEntities.values();
    }

    /**
     * Keeps every cached query over componentType in step with entity, after it gained or lost a component of that type
     *
     * @param entity The entity whose components changed
     * @param componentType The type of component it gained or lost
     */
    protected void updateQueryCache(Entity entity, Class<? extends Component> componentType) {
        //Updated in place rather than dropped: entities spawn and despawn every frame while a world streams in, and rebuilding
        //each query over them on its next call cost more than the queries saved. Locked with getEntitiesWith's build, so a
        //query can't cache a result this change made stale
        synchronized (entityQueryCache) {
            entityQueryCache.forEach((key, entities) -> {
                if (!key.contains(componentType)) return;
                if (hasAll(entity, key)) entities.add(entity);
                else entities.remove(entity);
            });
        }
        //views only lose entities this way; whoever fills one decides what joins it
        for (var view : views.values()) {
            if (view.query.contains(componentType) && !hasAll(entity, view.query)) view.entities.remove(entity);
        }
    }

    /**
     * Creates a view: a narrowed form of the query for componentTypes, empty until filled, see {@link EntityView}
     * @param identifier The identifier systems and mods find it by with {@link #getView(Identifier)}
     * @param componentTypes The query it narrows; every entity it holds has all of these
     * @return The new view
     */
    @SafeVarargs
    public final EntityView createView(Identifier identifier, Class<? extends Component>... componentTypes) {
        var view = new EntityView(this, componentTypes);
        if (views.putIfAbsent(identifier, view) != null) Log.crash("Entity view already exists: " + identifier);
        return view;
    }

    /**
     * @return The view created under identifier, or null if there is none
     */
    public EntityView getView(Identifier identifier) {
        return views.get(identifier);
    }

    static boolean hasAll(Entity entity, List<Class<? extends Component>> componentTypes) {
        for (Class<? extends Component> componentType : componentTypes) {
            if (!entity.hasComponent(componentType)) return false;
        }
        return true;
    }

    /**
     * @param componentTypes a list of component types which an entity returned must have
     * @return the set of entities which match this selection
     */
    @SafeVarargs
    public final Set<Entity> getEntitiesWith(Class<? extends Component>... componentTypes) {

        //Early exit for unregistered components
        for (Class<? extends Component> componentType : componentTypes) {
            if (!componentPool.hasType(componentType)) Log.crash("No component of type found: " + componentType);
        }

        //check the cache if this query has been made before. A cached set stays live, kept in step as entities change (see
        //updateQueryCache); it is concurrent, so callers can iterate one while entities are spawned, changed or freed, on this
        //thread or others, and see each change or not. The varargs array is the key as it is: no string is built per query, and
        //callers never change it
        var queryKey = Arrays.asList(componentTypes);
        var cached = entityQueryCache.get(queryKey);
        if (cached != null) return cached;

        synchronized (entityQueryCache) {
            //Walks only the smallest component's entities, checking the others' sets for each, instead of copying every set
            Set<Entity> smallest = null;
            for (Class<? extends Component> componentType : componentTypes) {
                Set<Entity> entities = activeComponents.get(componentType);
                if (smallest == null || entities.size() < smallest.size()) smallest = entities;
            }
            Set<Entity> common = ConcurrentHashMap.newKeySet();
            if (smallest != null) {
                candidates:
                for (Entity entity : smallest) {
                    for (Class<? extends Component> componentType : componentTypes) {
                        if (!activeComponents.get(componentType).contains(entity)) continue candidates;
                    }
                    common.add(entity);
                }
            }

            //Cache this query, empty results included so they aren't rebuilt on every call
            entityQueryCache.put(queryKey, common);

            return common;
        }
    }

    /**
     * @param componentTypes a list of component types which the entity returned must have
     * @return an entity which matches this selection
     */
    @SafeVarargs
    public final Entity getFirstEntityWith(Class<? extends Component>... componentTypes) {
        return getEntitiesWith(componentTypes).iterator().next();
    }

    /**
     * Runs action for each entity with a {@link PositionComponent} within radius of center, one at center included. Once
     * {@link #updateSpatialIndex} has run, only the grid cells around center are checked: entities are found in the cell they
     * were in at the last update, measured at their current position, and freed ones are skipped. Before that, every positioned
     * entity is checked. Any thread may call it: each update publishes a new grid, so a search sees one whole grid
     *
     * @param center The point to search around
     * @param radius The distance to search within
     * @param action Run once per entity found
     */
    public void forEachWithin(Vector3dc center, float radius, Consumer<Entity> action) {
        spatialIndex.forEachWithin(this, center, radius, action);
    }

    /**
     * Rebuilds the grid {@link #forEachWithin} searches from every positioned entity, e.g. once per tick by a
     * {@link SpatialIndexSystem} early in a routine
     */
    public void updateSpatialIndex() {
        spatialIndex.rebuild(this);
    }

    /**
     * @param cellSize The edge of each cell of the spatial index, 16 units by default, close to the usual query radius: larger
     *                 checks more entities per query, smaller more cells. Takes effect at the next update
     */
    public void setSpatialIndexCellSize(float cellSize) {
        spatialIndex.cellSize = cellSize;
    }

    /**
     * Gets the entity in this Manager with the specified ID if it exists
     *
     * @param id the UUID of this entity (you can use UUID.fromString() to get this if you only have a string)
     * @return the entity requested or null
     */
    public Entity getEntityWithID(UUID id) {
        return activeEntities.get(id);
    }

    /**
     * Creates and registers a system of class type specified
     *
     * @param systemClass The class for the type of system you wish to create
     * @param <T> The class for the type of system you want to create
     * @return The system you just created
     */
    public <T extends System> T createSystem(Class<T> systemClass) {
        try {
            T system = ClassUtils.createInstance(systemClass);
            systems.put(systemClass, system);

            String stringId = systemClass.getSimpleName().toLowerCase(Locale.ROOT).replace("system", "");
            systemNameToClassMap.put(stringId, systemClass);

            return system;
        } catch (ReflectionException e) {
            throw new RuntimeException(e.getCause());
        }
    }

    /**
     * @param name The simple name of the system class (without "System" suffix)
     * @return the class of the system requested
     */
    public Class<? extends System> getSystemClass(String name) {
        return systemNameToClassMap.get(name);
    }

    /**
     * @param systemClass The class which represents which system we want to retrieve
     * @return the instance in this manager of the requested system, or null if it wasn't created
     */
    @SuppressWarnings("unchecked")
    public <T extends System> T getSystem(Class<T> systemClass) {
        return (T) systems.get(systemClass);
    }

    /**
     * Frees all entities which should not be persistent between scenes
     */
    public void freeNonPersistentEntities() {
        Set<Entity> entitiesToFree = new HashSet<>();
        for (Entity entity : activeEntities.values()) {
            if (!entity.isPersistent()) entitiesToFree.add(entity);
        }
        entitiesToFree.forEach(this::freeEntity);
    }

    /**
     * Removes the entity from the active entity list and adds it back to the entity pool for later use
     * @param entity The entity that is no longer in use
     */
    public void freeEntity(Entity entity) {
        entity.removeAllComponents();
        activeEntities.remove(entity.getID());
        // both directions, before the entity goes back to the pool, so no relationship names its object once it is reused
        for (String relationshipType : getRelationshipTypes()) {
            clearRelationships(entity, relationshipType);
            Set<Entity> entities = inverseRelationships(relationshipType).remove(entity);
            if (entities != null) {
                for (Entity entity2 : entities) relationships(relationshipType).getOrDefault(entity2, Collections.emptySet()).remove(entity);
            }
        }
        entityPool.free(entity);
    }

    /**
     * Tells the ECS Manager what types of relationships to account for
     * @param relationshipType a string representing a type of relationship
     */
    public void registerRelationshipType(String relationshipType) {
        entityRelationships.put(relationshipType, new ConcurrentHashMap<>());
        inverseEntityRelationships.put(relationshipType, new ConcurrentHashMap<>());
    }

    /**
     * @return All registered types of relationship tracked by this manager
     */
    public Set<String> getRelationshipTypes() {
        return entityRelationships.keySet();
    }

    /**
     * Adds a relationship between two entities in semantic order
     * Ex. entity1 hates entity2 or entity3 isAfraidOf entity4
     * @param entity1 The entity who the relationship is decided by
     * @param relationshipType The type of relationship
     * @param entity2 The entity the relationship applies to
     */
    public void addRelationship(Entity entity1, String relationshipType, Entity entity2) {
        relationships(relationshipType).computeIfAbsent(entity1, a -> ConcurrentHashMap.newKeySet()).add(entity2);
        inverseRelationships(relationshipType).computeIfAbsent(entity2, a -> ConcurrentHashMap.newKeySet()).add(entity1);
    }

    /**
     * One-sidedly removes a relationship between two entities semantically
     * Ex. entity1 (no longer) hates entity2
     * @param entity1 The entity who the relationship is decided by
     * @param relationshipType The type of relationship
     * @param entity2 The entity the relationship applies to
     */
    public void removeRelationship(Entity entity1, String relationshipType, Entity entity2) {
        relationships(relationshipType).getOrDefault(entity1, Collections.emptySet()).remove(entity2);
        inverseRelationships(relationshipType).getOrDefault(entity2, Collections.emptySet()).remove(entity1);
    }

    /**
     * Removes every relationship of a type that entity has toward others
     * Ex. entity (no longer) hates anyone
     * @param entity The entity whose relationships to remove
     * @param relationshipType The type of relationship
     */
    public void clearRelationships(Entity entity, String relationshipType) {
        Set<Entity> entities = relationships(relationshipType).remove(entity);
        if (entities == null) return;
        for (Entity entity2 : entities) inverseRelationships(relationshipType).getOrDefault(entity2, Collections.emptySet()).remove(entity);
    }

    /**
     * Gets all entities that have a relationship towards the provided entity semantically
     * gets all entities that "hates" {@param entity}
     * @param relationshipType The type of relationship
     * @param entity The entity the relationship applies to
     * @return All entities that have a relationship towards the provided entity semantically
     */
    public Set<Entity> getAllEntitiesThat(String relationshipType, Entity entity) {
        return inverseRelationships(relationshipType).getOrDefault(entity, Collections.emptySet());
    }

    /**
     * Gets all entities that an entity has a specific relationship with semantically
     * gets all entities that {@param entity} "hates"
     * @param entity The entity who has the relationship
     * @param relationshipType The type of relationship
     * @return all entities that entity has the given relationship with
     */
    public Set<Entity> getAllEntitiesThat(Entity entity, String relationshipType) {
        return relationships(relationshipType).getOrDefault(entity, Collections.emptySet());
    }

    /**
     * Test if a relationship between two entities exists semantically
     * Does entity1 hate entity2
     * @param entity1 The entity with the relationship
     * @param relationshipType The type of relationship
     * @param entity2 The entity which the relationship pertains to
     * @return if a relationship between two entities exists
     */
    public boolean entityHasRelationship(Entity entity1, String relationshipType, Entity entity2) {
        return relationships(relationshipType).getOrDefault(entity1, Collections.emptySet()).contains(entity2);
    }

    /**
     * @return An unmodifiable map of primary entity relationships
     */
    public Map<String, Map<Entity, Set<Entity>>> getEntityRelationships() {
        return Collections.unmodifiableMap(entityRelationships);
    }

    /**
     * @return An unmodifiable map of inverse entity relationships
     */
    public Map<String, Map<Entity, Set<Entity>>> getInverseEntityRelationships() {
        return Collections.unmodifiableMap(inverseEntityRelationships);
    }

    // A registered relationship type's map, failing with its name instead of a NullPointerException for an unregistered one
    private Map<Entity, Set<Entity>> relationships(String relationshipType) {
        return registered(entityRelationships, relationshipType);
    }

    private Map<Entity, Set<Entity>> inverseRelationships(String relationshipType) {
        return registered(inverseEntityRelationships, relationshipType);
    }

    private static Map<Entity, Set<Entity>> registered(Map<String, Map<Entity, Set<Entity>>> relationships, String relationshipType) {
        var map = relationships.get(relationshipType);
        if (map == null) throw new IllegalArgumentException("Unregistered relationship type: " + relationshipType);
        return map;
    }

    public List<Class> getComponents() {
        return componentPool.getTypes();
    }

    public interface EntityTemplateCreationCallback {
        void copyComponents(Entity entity);
    }
}
