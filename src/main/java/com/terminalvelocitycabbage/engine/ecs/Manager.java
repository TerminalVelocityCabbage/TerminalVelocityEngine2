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
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The Manager is what any implementation should interact with to "manage" their entities components and systems.
 * This is where you register your systems, add your entities, and store your components.
 * Entities can be created, given components, queried and freed from several threads at once (e.g. world generation workers
 * spawning entities while systems run). Each entity is used by one thread at a time. A query lists an entity from when it has the
 * components asked for, or all of those it is created with (see {@link #createEntity(UUID, Identifier, Consumer)}), until it is about to
 * lose one: where another thread may free it or remove one meanwhile, its component may be null by the time it is read.
 * Registering components, systems, templates and relationship types happens during init only.
 */
public class Manager {

    //The pool of free components
    MultiPool componentPool;
    //Creates entities, but keeps none: code still holding a freed one would find it had become another entity
    ReflectionPool<Entity> entityPool;
    //The list of active entities
    Map<UUID, Entity> activeEntities;
    //The list of entity Templates
    Registry<Pair<Entity, EntityTemplateCreationCallback>> entityTemplates;

    //The list of systems that runs on this manager
    Map<Class<? extends System>, System> systems;

    //Which entities have which components
    final EntityQueries queries = new EntityQueries();

    //A list of components and their identifiers
    Map<String, Class<? extends Component>> componentNameToClassMap;

    //A list of systems and their identifiers
    Map<String, Class<? extends System>> systemNameToClassMap;

    //Reads and writes entities
    private final EntitySerializer serializer = new EntitySerializer();

    //Positioned entities by grid cell, for forEachWithin
    final SpatialIndex spatialIndex = new SpatialIndex();

    //Stores entity relationships
    private final Relationships relationships = new Relationships();

    public Manager() {
        entityTemplates = new Registry<>();

        activeEntities = new ConcurrentHashMap<>();
        systems = new HashMap<>();

        componentPool = new MultiPool();
        entityPool = new ReflectionPool<>(Entity.class, 0, 0);

        componentNameToClassMap = new HashMap<>();
        systemNameToClassMap = new HashMap<>();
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
        queries.register(componentType);
    }

    /**
     * Adds a component that is written with its entity by {@link #writeEntity} and read back by {@link #readEntity}
     * @param componentType the class of the component you wish to add to the pool
     * @param identifier what the component is written under, stable across versions so older saves still read
     * @param <T> The type of the component, must extend {@link SerializableComponent}
     */
    public <T extends SerializableComponent> void registerComponent(Class<T> componentType, Identifier identifier) {
        registerComponent(componentType);
        serializer.register(componentType, identifier);
    }

    public Class<? extends Component> getComponentClass(String name) {
        return componentNameToClassMap.get(name);
    }

    /**
     * Gets a component of the type requested from the componentTypeSet and gives it to an entity, see {@link Entity#addComponent}
     * @param type the class of the component you wish to retrieve
     * @param obtainer the entity that gets the component
     * @param <T> any component which extends {@link Component}
     * @return a component object from the componentTypeSet of the type requested.
     */
    public <T extends Component> T obtainComponent(Class<T> type, Entity obtainer) {
        if (!componentPool.hasType(type)) Log.crash("Could not retrieve pool of type " + type.getName() + " has this pool been added?", new RuntimeException("No pool exists of type " + type.getName()));
        var component = componentPool.obtain(type);
        obtainer.setComponent(component); //before any query lists it, so none finds the entity without it
        if (obtainer.listed) queries.add(obtainer, type);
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
        return createEntity(id, null, _ -> {});
    }

    /**
     * creates a new entity which no other thread finds, by query or id, before setup is done with it. For entities other threads may
     * look for as they appear: those given their components after creation are listed as soon as they have the first ones
     *
     * @param id the id of the new entity, which no active entity of this manager may already have
     * @param template the template whose components it starts with, or null
     * @param setup adds and sets the rest of its components
     * @return the newly created entity
     */
    public Entity createEntity(UUID id, Identifier template, Consumer<Entity> setup) {
        Entity entity = entityPool.obtain();
        entity.setManager(this);
        entity.setID(id);
        entity.listed = false;
        if (template != null) {
            var registered = getTemplateEntity(template);
            if (registered == null) Log.crash("Could not find entity template: " + template);
            registered.getValue1().copyComponents(entity);
            entity.template = template;
        }
        setup.accept(entity);
        //replacing the other would leave it in every query with no way to find it by its id and free it
        if (activeEntities.putIfAbsent(id, entity) != null) {
            entity.removeAllComponents();
            throw new IllegalArgumentException("An active entity already has the id " + id);
        }
        entity.list();
        return entity;
    }

    /**
     * creates a new entity with a copy of each component of another, and adds it to the active entities list for modification later.
     * See {@link FieldMapper} for which values the two get their own of and which they share. A component marks a field
     * {@code transient} if each entity needs one of its own (e.g. a brain), which the new entity's component then starts without
     *
     * @param template the entity to copy
     * @return the newly created entity
     */
    public Entity duplicateEntity(Entity template) {
        return createEntity(UUID.randomUUID(), null, entity -> {
            entity.copyFrom(template);
            entity.template = template.template;
        });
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
        return createEntity(id, template, _ -> {});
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
        serializer.write(entity, out);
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
        return serializer.read(this, in);
    }

    /**
     * @return the list of active entities on this manager
     */
    public Collection<Entity> getEntities() {
        return activeEntities.values();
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
        if (queries.views.putIfAbsent(identifier, view) != null) Log.crash("Entity view already exists: " + identifier);
        return view;
    }

    /**
     * @return The view created under identifier, or null if there is none
     */
    public EntityView getView(Identifier identifier) {
        return queries.views.get(identifier);
    }

    /**
     * @param componentTypes a list of component types which an entity returned must have
     * @return the set of entities which match this selection, which callers can't change but which follows the entities as they change
     */
    @SafeVarargs
    public final Set<Entity> getEntitiesWith(Class<? extends Component>... componentTypes) {
        return queries.find(componentTypes);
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
     * Removes the entity from the active entity list and frees its components for other entities to use
     * @param entity The entity that is no longer in use
     */
    public void freeEntity(Entity entity) {
        entity.removeAllComponents();
        activeEntities.remove(entity.getID());
        relationships.forget(entity);
        entityPool.free(entity);
    }

    /**
     * Tells the ECS Manager what types of relationships to account for
     * @param relationshipType a string representing a type of relationship
     */
    public void registerRelationshipType(String relationshipType) {
        relationships.register(relationshipType);
    }

    /**
     * @return All registered types of relationship tracked by this manager
     */
    public Set<String> getRelationshipTypes() {
        return relationships.forward.keySet();
    }

    /**
     * Adds a relationship between two entities in semantic order
     * Ex. entity1 hates entity2 or entity3 isAfraidOf entity4
     * @param entity1 The entity who the relationship is decided by
     * @param relationshipType The type of relationship
     * @param entity2 The entity the relationship applies to
     */
    public void addRelationship(Entity entity1, String relationshipType, Entity entity2) {
        relationships.add(entity1, relationshipType, entity2);
    }

    /**
     * One-sidedly removes a relationship between two entities semantically
     * Ex. entity1 (no longer) hates entity2
     * @param entity1 The entity who the relationship is decided by
     * @param relationshipType The type of relationship
     * @param entity2 The entity the relationship applies to
     */
    public void removeRelationship(Entity entity1, String relationshipType, Entity entity2) {
        relationships.remove(entity1, relationshipType, entity2);
    }

    /**
     * Removes every relationship of a type that entity has toward others
     * Ex. entity (no longer) hates anyone
     * @param entity The entity whose relationships to remove
     * @param relationshipType The type of relationship
     */
    public void clearRelationships(Entity entity, String relationshipType) {
        relationships.clear(entity, relationshipType);
    }

    /**
     * Gets all entities that have a relationship towards the provided entity semantically
     * gets all entities that "hates" {@param entity}
     * @param relationshipType The type of relationship
     * @param entity The entity the relationship applies to
     * @return All entities that have a relationship towards the provided entity semantically
     */
    public Set<Entity> getAllEntitiesThat(String relationshipType, Entity entity) {
        return Relationships.of(relationships.inverse, relationshipType, entity);
    }

    /**
     * Gets all entities that an entity has a specific relationship with semantically
     * gets all entities that {@param entity} "hates"
     * @param entity The entity who has the relationship
     * @param relationshipType The type of relationship
     * @return all entities that entity has the given relationship with
     */
    public Set<Entity> getAllEntitiesThat(Entity entity, String relationshipType) {
        return Relationships.of(relationships.forward, relationshipType, entity);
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
        return getAllEntitiesThat(entity1, relationshipType).contains(entity2);
    }

    /**
     * @return An unmodifiable map of primary entity relationships
     */
    public Map<String, Map<Entity, Set<Entity>>> getEntityRelationships() {
        return Collections.unmodifiableMap(relationships.forward);
    }

    /**
     * @return An unmodifiable map of inverse entity relationships
     */
    public Map<String, Map<Entity, Set<Entity>>> getInverseEntityRelationships() {
        return Collections.unmodifiableMap(relationships.inverse);
    }

    public List<Class> getComponents() {
        return componentPool.getTypes();
    }

    public interface EntityTemplateCreationCallback {
        void copyComponents(Entity entity);
    }
}
