package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.pools.Poolable;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.FieldMapper;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * An entity is meant to be a container for components, provided is a Collection for your components
 * the entity also carries a unique identifier in case you need to retrieve a specific entity at any point in time.
 * Should be created with the {@link Manager#createEntity()} method to ensure that this entity is properly managed.
 */
public class Entity implements Poolable {

    //The manager that manages this entity
    private Manager manager;
    //The unique identifier of this entity
    private UUID uniqueID;
    //A dense index per component class, so each entity keeps its components in an array slot rather than a hash map: systems
    //read several components per entity per frame, and the per-entity maps' scattered nodes dominated a profile of those reads
    private static final AtomicInteger NEXT_INDEX = new AtomicInteger();
    private static final ClassValue<Integer> INDEX = new ClassValue<>() {
        @Override
        protected Integer computeValue(Class<?> type) {
            return NEXT_INDEX.getAndIncrement();
        }
    };
    //The components that define this entity, at their class's index; null where it has none
    private Component[] components = new Component[0];
    private int componentCount;
    //Whether this entity is persistent or not
    boolean persistent;
    //The template this entity was created from, or null, written with it so a reader rebuilds it from the same one
    Identifier template;

    /**
     * Creates a new entity object, this should not be instantiated on its own but should rather be created with
     * the {@link Manager#createEntity()} method so that the entity can interact with the manager's pools.
     */
    protected Entity() {
    }

    protected Entity(Manager manager) {
        this();
        setManager(manager);
    }

    /**
     * @param manager the manager of this entity
     */
    protected void setManager(Manager manager) {
        this.manager = manager;
    }

    /**
     * @return the manager of this entity, e.g. to query the entities around it
     */
    public Manager getManager() {
        return manager;
    }

    public <T extends Component> T addComponent(Class<T> componentClass) {
        if (hasComponent(componentClass)) {
            Log.warn("Tried to add component " + componentClass.getName() + " to entity with id " + getID() + " which already contains it");
        }
        int index = INDEX.get(componentClass);
        if (index >= components.length) components = Arrays.copyOf(components, index + 1);
        if (components[index] == null) componentCount++;
        components[index] = manager.obtainComponent(componentClass, this);
        manager.updateQueryCache(this, componentClass);
        return getComponent(componentClass);
    }

    protected void copyFrom(Entity entity) {
        for (Component component : entity.components) {
            if (component != null) this.addConfiguredComponent(component);
        }
    }

    private void addConfiguredComponent(Component component) {
        try {
            Class<? extends Component> componentClass = component.getClass();
            Component obtained = addComponent(componentClass);
            FieldMapper.copy(component, obtained);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * @param componentClass The class of the component you want to retrieve from this entity
     * @param <T> A class that implements {@link Component}
     * @return The component requested or null
     */
    @SuppressWarnings("unchecked")
    public <T extends Component> T getComponent(Class<T> componentClass) {
        //One lookup: components are never stored as null, so a miss means the entity lacks it. Systems call this per entity per frame
        T component = getComponentUnsafe(componentClass);
        if (component == null) Log.warn("Entity does not contain component " + componentClass.getName() + " but it was attempted to be retrieved.");
        return component;
    }

    /**
     * Does the same as above but without logs if you are certain this entity contains the specified component
     *
     * @param componentClass The class of the component you want to retrieve from this entity
     * @param <T> A class that implements {@link Component}
     * @return The component requested or null
     */
    public <T extends Component> T getComponentUnsafe(Class<T> componentClass) {
        int index = INDEX.get(componentClass);
        return index < components.length ? (T) components[index] : null;
    }

    /**
     * Tests whether a component exists on this entity
     *
     * @param componentClass The class of the component you want to know if this entity possesses
     * @param <T> A class that implements {@link Component}
     * @return A boolean representing whether this entity contains the specified component
     */
    public <T extends Component> boolean hasComponent(Class<T> componentClass) {
        return getComponentUnsafe(componentClass) != null;
    }

    /**
     * Removes a component from this entity
     *
     * @param componentClass The class of the component you wish to remove
     * @param <T> Any class that implements {@link Component}
     */
    public <T extends Component> void removeComponent(Class<T> componentClass) {
        getComponent(componentClass).setDefaults();
        manager.componentPool.free(getComponent(componentClass));
        manager.activeComponents.get(componentClass).remove(this);
        components[INDEX.get(componentClass)] = null;
        componentCount--;
        manager.updateQueryCache(this, componentClass);
    }

    /**
     * Removes all components from this entity
     */
    public void removeAllComponents() {
        //if (manager != null)
        for (int i = 0; i < components.length; i++) {
            var component = components[i];
            if (component == null) continue;
            //components are obtained from the pool by their exact class, so it is the class they were added under
            manager.componentPool.free(component);
            manager.activeComponents.get(component.getClass()).remove(this);
            components[i] = null; //before the update, so the entity no longer matches queries over it
            manager.updateQueryCache(this, component.getClass());
        }
        componentCount = 0;
    }

    public void setID(UUID uniqueID) {
        this.uniqueID = uniqueID;
    }

    /**
     * @return the unique identifier for this entity
     */
    public UUID getID() {
        return uniqueID;
    }

    /**
     * @return the identifier of the template this entity was created from, or null if it wasn't
     */
    public Identifier getTemplate() {
        return template;
    }

    /**
     * @return a boolean to represent whether this entity has any components
     */
    public boolean isEmpty() {
        return componentCount == 0;
    }

    /**
     * @return If this entity is persistent
     */
    public boolean isPersistent() {
        return persistent;
    }

    /**
     * @param persistent whether this entity should be persistent between scene swapping
     */
    public void setPersistent(boolean persistent) {
        this.persistent = persistent;
    }

    /**
     * Frees this entity from the manager's pools. This entity should not be used after this method is called.
     */
    public void free() {
        manager.freeEntity(this);
    }

    /**
     * resets this entity to it's empty usable state. This usually occurs when this entity is added back to the
     * entity pool for later use. It assigns this entity a new uuid and clears all components
     */
    @Override
    public void setDefaults() {
        uniqueID = UUID.randomUUID();
    }

    @Override
    public String toString() {
        return "Entity{" +
                "manager=" + manager +
                ", uniqueID=" + uniqueID +
                ", components=" + Arrays.toString(components) +
                ", persistent=" + persistent +
                '}';
    }
}
