package com.terminalvelocitycabbage.engine.networking;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3i;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What a packet is read from. The other side may have sent anything, so sizes are checked against what is left before anything of
 * that size is made
 */
public class PacketInput extends DataInputStream {

    public PacketInput(byte[] bytes) {
        super(new ByteArrayInputStream(bytes));
    }

    /**
     * Reads one value of a type, usually one of the methods below
     */
    public interface Reader<T> {
        T read() throws IOException;
    }

    public UUID readUuid() throws IOException {
        return new UUID(readLong(), readLong());
    }

    public Identifier readIdentifier() throws IOException {
        return Identifier.fromString(readUTF());
    }

    public <E extends Enum<E>> E readEnum(Class<E> type) throws IOException {
        return Enum.valueOf(type, readUTF());
    }

    public Vector3i readVector3i() throws IOException {
        return new Vector3i(readInt(), readInt(), readInt());
    }

    public Vector3f readVector3f() throws IOException {
        return new Vector3f(readFloat(), readFloat(), readFloat());
    }

    public Vector3d readVector3d() throws IOException {
        return new Vector3d(readDouble(), readDouble(), readDouble());
    }

    public byte[] readByteArray() throws IOException {
        return readNBytes(readSize());
    }

    /**
     * Null if a null was written
     */
    public <T> T readNullable(Reader<T> reader) throws IOException {
        return readBoolean() ? reader.read() : null;
    }

    public <T> List<T> readList(Reader<T> reader) throws IOException {
        List<T> values = new ArrayList<>();
        for (int left = readSize(); left > 0; left--) values.add(reader.read());
        return values;
    }

    //Of something that takes at least a byte each
    private int readSize() throws IOException {
        int size = readInt();
        if (size < 0 || size > available()) throw new IOException("a size of " + size + " with " + available() + " bytes left");
        return size;
    }
}
