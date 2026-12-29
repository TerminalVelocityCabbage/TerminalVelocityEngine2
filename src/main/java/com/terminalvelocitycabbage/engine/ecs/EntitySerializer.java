package com.terminalvelocitycabbage.engine.ecs;

import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The format entities are saved and sent in, behind {@link Manager#writeEntity} and {@link Manager#readEntity}
 */
final class EntitySerializer {

    //The identifiers serializable components are written under, both ways
    private final Map<Class<? extends SerializableComponent>, Identifier> identifiers = new LinkedHashMap<>();
    private final Map<Identifier, Class<? extends SerializableComponent>> types = new HashMap<>();

    void register(Class<? extends SerializableComponent> componentType, Identifier identifier) {
        identifiers.put(componentType, identifier);
        types.put(identifier, componentType);
    }

    void write(Entity entity, DataOutput out) throws IOException {
        out.writeLong(entity.getID().getMostSignificantBits());
        out.writeLong(entity.getID().getLeastSignificantBits());
        out.writeBoolean(entity.template != null);
        if (entity.template != null) out.writeUTF(entity.template.toString());
        List<Class<? extends SerializableComponent>> written = new ArrayList<>();
        for (var type : identifiers.keySet()) if (entity.hasComponent(type)) written.add(type);
        out.writeInt(written.size());
        for (var type : written) {
            //each one length-prefixed, so a reader without its type registered can skip it
            var bytes = new ByteArrayOutputStream();
            entity.getComponentUnsafe(type).write(new DataOutputStream(bytes));
            out.writeUTF(identifiers.get(type).toString());
            out.writeInt(bytes.size());
            out.write(bytes.toByteArray());
        }
    }

    Entity read(Manager manager, DataInput in) throws IOException {
        var id = new UUID(in.readLong(), in.readLong());
        var template = in.readBoolean() ? Identifier.fromString(in.readUTF()) : null;
        int count = in.readInt();
        Map<Class<? extends SerializableComponent>, byte[]> components = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            var type = types.get(Identifier.fromString(in.readUTF()));
            var bytes = new byte[in.readInt()];
            in.readFully(bytes);
            if (type != null) components.put(type, bytes);
        }
        var active = manager.getEntityWithID(id);
        if (active != null) {
            fill(active, components);
            return active;
        }
        return manager.createEntity(id, template != null && manager.hasEntityTemplate(template) ? template : null, entity -> {
            entity.template = template; //kept even when unregistered here, so writing it again doesn't lose it
            fill(entity, components);
        });
    }

    private static void fill(Entity entity, Map<Class<? extends SerializableComponent>, byte[]> components) {
        components.forEach((type, bytes) -> {
            var component = entity.hasComponent(type) ? entity.getComponentUnsafe(type) : entity.addComponent(type);
            try {
                component.read(new DataInputStream(new ByteArrayInputStream(bytes)));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }
}
