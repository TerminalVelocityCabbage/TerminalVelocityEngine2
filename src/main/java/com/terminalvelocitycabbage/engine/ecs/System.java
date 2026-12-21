package com.terminalvelocitycabbage.engine.ecs;

import java.util.List;
import java.util.function.Consumer;

/**
 * A system that operates on any family of components. Should be extended into a useful system then added to your
 * {@link Manager} with {@link Manager#createSystem(Class)} to operate on the filtered entities which are retrieved
 * using an {@link ComponentFilter}.
 */
public abstract class System {

    private EntityView view; // null to work on every match

    protected System() { }

    /**
     * Narrows this system to a view: from then on, a system that iterates with {@link #forEachWith} works on those of the view's
     * entities that match its query instead of every match. Lets one stage (culling, say) spare every later system the entities
     * it ruled out
     * @param view The view to work on, or null to work on every match again
     */
    public void narrowTo(EntityView view) {
        this.view = view;
    }

    /**
     * Runs action on each entity this update works on: every one with all of componentTypes or, once narrowed, each of the
     * view's entities that has them
     */
    @SafeVarargs
    protected final void forEachWith(Manager manager, Consumer<Entity> action, Class<? extends Component>... componentTypes) {
        if (view == null) {
            manager.getEntitiesWith(componentTypes).forEach(action);
            return;
        }
        var query = List.of(componentTypes);
        for (var entity : view) if (Manager.hasAll(entity, query)) action.accept(entity);
    }

    /**
     * @param manager The ECS manager
     * @param deltaTime
     */
    public abstract void update(Manager manager, float deltaTime);
}
