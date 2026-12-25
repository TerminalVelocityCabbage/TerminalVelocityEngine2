package com.terminalvelocitycabbage.engine.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Externalizable;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Copies every field of an object to another, private ones included, except static and transient ones. The other gets its own copy of
 * an array or anything {@link Cloneable} (vectors, most collections), one level deep, and shares any other object. A final field
 * can't be given another object, so its collection or vector is filled instead, and any other object in it is left as it is
 */
public class FieldMapper {

    public static void copy(Object from, Object to) throws Exception {
        FieldMapper.copy(from, to, Object.class);
    }

    public static void copy(Object from, Object to, Class depth) throws Exception {
        List<Field> toFields = collectFields(to.getClass(), depth);
        Field target;
        for (Field source : collectFields(from.getClass(), depth)) {
            if ((target = findAndRemove(source, toFields)) == null) continue;
            source.setAccessible(true);
            target.setAccessible(true);
            if (Modifier.isFinal(target.getModifiers())) fill(target.get(to), source.get(from));
            else target.set(to, copyOf(source.get(from)));
        }
    }

    private static Object copyOf(Object value) throws Exception {
        if (value == null) return null;
        if (value.getClass().isArray()) {
            int length = Array.getLength(value);
            Object copy = Array.newInstance(value.getClass().getComponentType(), length);
            System.arraycopy(value, 0, copy, 0, length);
            return copy;
        }
        return value instanceof Cloneable ? value.getClass().getMethod("clone").invoke(value) : value;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void fill(Object target, Object value) throws Exception {
        if (Objects.equals(target, value)) return; //which unmodifiable collections usually are
        if (target instanceof Map map && value instanceof Map values) {
            map.clear();
            map.putAll(values);
        } else if (target instanceof Collection collection && value instanceof Collection values) {
            collection.clear();
            collection.addAll(values);
        } else if (target instanceof Externalizable copy && value instanceof Externalizable source) { //every JOML type
            var bytes = new ByteArrayOutputStream();
            try (var out = new ObjectOutputStream(bytes)) { source.writeExternal(out); }
            try (var in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) { copy.readExternal(in); }
        }
    }

    private static List<Field> collectFields(Class c, Class depth) {
        List<Field> fields = new ArrayList<>();
        for (; c != null && c != depth; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if ((field.getModifiers() & (Modifier.STATIC | Modifier.TRANSIENT)) == 0) fields.add(field);
            }
        }
        return fields;
    }

    private static Field findAndRemove(Field field, List<Field> fields) {
        Field actual;
        for (Iterator<Field> i = fields.iterator(); i.hasNext();) {
            actual = i.next();
            if (field.getName().equals(actual.getName())
                    && field.getType().equals(actual.getType())) {
                i.remove();
                return actual;
            }
        }
        return null;
    }
}
