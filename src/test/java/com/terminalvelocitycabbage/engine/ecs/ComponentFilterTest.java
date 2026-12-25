package com.terminalvelocitycabbage.engine.ecs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ComponentFilterTest {

    public static class A implements Component { @Override public void setDefaults() {} }
    public static class B implements Component { @Override public void setDefaults() {} }
    public static class C implements Component { @Override public void setDefaults() {} }

    private Manager manager;
    private Entity none, a, b, ab, abc;

    @BeforeEach
    void setup() {
        manager = new Manager();
        manager.registerComponent(A.class);
        manager.registerComponent(B.class);
        manager.registerComponent(C.class);
        none = entity();
        a = entity(A.class);
        b = entity(B.class);
        ab = entity(A.class, B.class);
        abc = entity(A.class, B.class, C.class);
    }

    @SafeVarargs
    private Entity entity(Class<? extends Component>... components) {
        var entity = manager.createEntity();
        for (var component : components) entity.addComponent(component);
        return entity;
    }

    private void assertAccepts(ComponentFilter.Builder filter, Entity... entities) {
        assertEquals(Set.of(entities), Set.copyOf(filter.build().filter(Set.copyOf(manager.getEntities()))));
    }

    @Test
    void anEmptyFilterAcceptsEverything() {
        assertAccepts(ComponentFilter.builder(), none, a, b, ab, abc);
    }

    @Test
    void allOf() {
        assertAccepts(ComponentFilter.builder().allOf(A.class, B.class), ab, abc);
    }

    @Test
    void anyOf() {
        assertAccepts(ComponentFilter.builder().anyOf(A.class, B.class), a, b, ab, abc);
        assertAccepts(ComponentFilter.builder().anyOf(A.class).anyOf(B.class), ab, abc); //one of each group
    }

    @Test
    void excludes() {
        assertAccepts(ComponentFilter.builder().excludes(B.class, C.class), none, a);
    }

    //exactly one: neither none of them nor several
    @Test
    void onlyOneOf() {
        assertAccepts(ComponentFilter.builder().onlyOneOf(A.class, B.class), a, b);
        assertAccepts(ComponentFilter.builder().onlyOneOf(A.class, C.class), a, ab);
        assertAccepts(ComponentFilter.builder().onlyOneOf(Set.of(C.class)), abc);
    }

    @Test
    void combined() {
        assertAccepts(ComponentFilter.builder().allOf(A.class).anyOf(B.class, C.class).excludes(C.class), ab);
    }
}
