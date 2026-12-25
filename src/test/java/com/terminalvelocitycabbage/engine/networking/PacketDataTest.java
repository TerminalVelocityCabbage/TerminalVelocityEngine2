package com.terminalvelocitycabbage.engine.networking;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PacketDataTest {

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final PacketOutput out = new PacketOutput(bytes);

    private PacketInput written() {
        return new PacketInput(bytes.toByteArray());
    }

    @Test
    void readsEveryTypeItWrites() throws IOException {
        var uuid = UUID.randomUUID();
        var identifier = new Identifier("game", "block", "stone");
        out.writeUuid(uuid);
        out.writeIdentifier(identifier);
        out.writeEnum(Side.SERVER);
        out.writeVector(new Vector3i(1, -2, Integer.MAX_VALUE));
        out.writeVector(new Vector3f(1.5f, -2, 3));
        out.writeVector(new Vector3d(1e300, -2, 3));
        out.writeByteArray(new byte[] {1, 2, 3});
        out.writeNullable("text", out::writeUTF);
        out.writeNullable(null, out::writeUTF);
        out.writeList(List.of("a", "b"), out::writeUTF);
        out.writeList(List.<String>of(), out::writeUTF);

        var in = written();
        assertEquals(uuid, in.readUuid());
        assertEquals(identifier, in.readIdentifier());
        assertEquals(Side.SERVER, in.readEnum(Side.class));
        assertEquals(new Vector3i(1, -2, Integer.MAX_VALUE), in.readVector3i());
        assertEquals(new Vector3f(1.5f, -2, 3), in.readVector3f());
        assertEquals(new Vector3d(1e300, -2, 3), in.readVector3d());
        assertArrayEquals(new byte[] {1, 2, 3}, in.readByteArray());
        assertEquals("text", in.readNullable(in::readUTF));
        assertNull(in.readNullable(in::readUTF));
        assertEquals(List.of("a", "b"), in.readList(in::readUTF));
        assertEquals(List.of(), in.readList(in::readUTF));
        assertEquals(0, in.available());
    }

    //Before making room for it, as anyone may send one
    @Test
    void refusesSizesLargerThanWhatIsLeft() throws IOException {
        for (int size : new int[] {-1, 2, Integer.MAX_VALUE}) {
            bytes.reset();
            out.writeInt(size);
            out.writeByte(0);
            assertThrows(IOException.class, () -> written().readByteArray(), "" + size);
            var in = written();
            assertThrows(IOException.class, () -> in.readList(in::readByte), "" + size);
        }
    }

    @Test
    void refusesDataCutShort() throws IOException {
        out.writeLong(1);
        assertThrows(EOFException.class, () -> written().readUuid());
    }
}
