package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

public class EntitySerializationTest {

    public static class HealthComponent implements SerializableComponent {
        int health;
        @Override public void setDefaults() { health = 10; }
        @Override public void write(DataOutput out) throws IOException { out.writeInt(health); }
        @Override public void read(DataInput in) throws IOException { health = in.readInt(); }
    }

    public static class NameComponent implements SerializableComponent {
        String name;
        @Override public void setDefaults() { name = ""; }
        @Override public void write(DataOutput out) throws IOException { out.writeUTF(name); }
        @Override public void read(DataInput in) throws IOException { name = in.readUTF(); }
    }

    public static class MarkerComponent implements Component {
        @Override public void setDefaults() { }
    }

    static final Identifier HEALTH = new Identifier("test", "component", "health");
    static final Identifier NAME = new Identifier("test", "component", "name");
    static final Identifier TEMPLATE = new Identifier("test", "entity_template", "thing");

    static byte[] write(Entity entity) throws IOException {
        var bytes = new ByteArrayOutputStream();
        entity.getManager().writeEntity(entity, new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    static Entity read(Manager manager, byte[] bytes) throws IOException {
        return manager.readEntity(new DataInputStream(new ByteArrayInputStream(bytes)));
    }

    @Test
    void roundTripsSerializableComponentsOnly() throws IOException {
        var from = new Manager();
        from.registerComponent(HealthComponent.class, HEALTH);
        from.registerComponent(MarkerComponent.class);
        var entity = from.createEntity();
        entity.addComponent(HealthComponent.class).health = 3;
        entity.addComponent(MarkerComponent.class);

        var to = new Manager();
        to.registerComponent(HealthComponent.class, HEALTH);
        to.registerComponent(MarkerComponent.class);
        var copy = read(to, write(entity));

        assertEquals(entity.getID(), copy.getID());
        assertEquals(3, copy.getComponent(HealthComponent.class).health);
        assertFalse(copy.hasComponent(MarkerComponent.class));
    }

    @Test
    void appliesTemplateThenOverridesIt() throws IOException {
        var manager = new Manager();
        manager.registerComponent(HealthComponent.class, HEALTH);
        manager.registerComponent(MarkerComponent.class);
        manager.createEntityTemplate(TEMPLATE, entity -> {
            entity.addComponent(HealthComponent.class).health = 20;
            entity.addComponent(MarkerComponent.class);
        });
        var entity = manager.createEntityFromTemplate(TEMPLATE);
        entity.getComponent(HealthComponent.class).health = 5;
        var bytes = write(entity);
        manager.freeEntity(entity);

        var copy = read(manager, bytes);
        assertEquals(TEMPLATE, copy.getTemplate());
        assertTrue(copy.hasComponent(MarkerComponent.class));
        assertEquals(5, copy.getComponent(HealthComponent.class).health);
    }

    @Test
    void skipsUnregisteredComponentsAndKeepsTemplate() throws IOException {
        var from = new Manager();
        from.registerComponent(NameComponent.class, NAME);
        from.registerComponent(HealthComponent.class, HEALTH);
        from.createEntityTemplate(TEMPLATE, entity -> {});
        var entity = from.createEntityFromTemplate(TEMPLATE);
        entity.addComponent(NameComponent.class).name = "rabbit";
        entity.addComponent(HealthComponent.class).health = 7;

        var to = new Manager();
        to.registerComponent(HealthComponent.class, HEALTH);
        var copy = read(to, write(entity));

        assertEquals(7, copy.getComponent(HealthComponent.class).health);
        assertEquals(TEMPLATE, copy.getTemplate());
    }

    @Test
    void updatesActiveEntityInPlace() throws IOException {
        var manager = new Manager();
        manager.registerComponent(HealthComponent.class, HEALTH);
        var entity = manager.createEntity();
        entity.addComponent(HealthComponent.class).health = 1;
        var bytes = write(entity);
        entity.getComponent(HealthComponent.class).health = 9;

        assertSame(entity, read(manager, bytes));
        assertEquals(1, entity.getComponent(HealthComponent.class).health);
    }
}
