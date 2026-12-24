package com.terminalvelocitycabbage.engine.networking;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector3dc;
import org.joml.Vector3fc;
import org.joml.Vector3ic;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collection;
import java.util.UUID;

/**
 * What a packet writes itself to. Each method has its counterpart in {@link PacketInput}
 */
public class PacketOutput extends DataOutputStream {

    public PacketOutput(OutputStream out) {
        super(out);
    }

    /**
     * Writes one value of a type, usually one of the methods below
     */
    public interface Writer<T> {
        void write(T value) throws IOException;
    }

    public void writeUuid(UUID uuid) throws IOException {
        writeLong(uuid.getMostSignificantBits());
        writeLong(uuid.getLeastSignificantBits());
    }

    public void writeIdentifier(Identifier identifier) throws IOException {
        writeUTF(identifier.toString());
    }

    /**
     * By name, so constants may be added or reordered
     */
    public void writeEnum(Enum<?> value) throws IOException {
        writeUTF(value.name());
    }

    public void writeVector(Vector3ic vector) throws IOException {
        writeInt(vector.x());
        writeInt(vector.y());
        writeInt(vector.z());
    }

    public void writeVector(Vector3fc vector) throws IOException {
        writeFloat(vector.x());
        writeFloat(vector.y());
        writeFloat(vector.z());
    }

    public void writeVector(Vector3dc vector) throws IOException {
        writeDouble(vector.x());
        writeDouble(vector.y());
        writeDouble(vector.z());
    }

    public void writeByteArray(byte[] bytes) throws IOException {
        writeInt(bytes.length);
        write(bytes);
    }

    /**
     * A value that may be null
     */
    public <T> void writeNullable(T value, Writer<T> writer) throws IOException {
        writeBoolean(value != null);
        if (value != null) writer.write(value);
    }

    public <T> void writeList(Collection<T> values, Writer<T> writer) throws IOException {
        writeInt(values.size());
        for (T value : values) writer.write(value);
    }
}
