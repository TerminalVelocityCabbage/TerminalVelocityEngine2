package com.terminalvelocitycabbage.engine.networking;

import com.github.simplenet.Client;
import com.github.simplenet.Server;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.zip.DeflaterOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class PacketRegistryTest {

    private static final int MAX_BYTES = 1000;

    private static final class Talk extends SerializablePacket {

        final String text;
        final UUID target; //null for everyone
        final List<Vector3d> places;

        Talk(String text, UUID target, List<Vector3d> places) {
            this.text = text;
            this.target = target;
            this.places = places;
        }

        Talk(PacketInput in) throws IOException {
            this(in.readUTF(), in.readNullable(in::readUuid), in.readList(in::readVector3d));
        }

        @Override
        public void write(PacketOutput out) throws IOException {
            out.writeUTF(text);
            out.writeNullable(target, out::writeUuid);
            out.writeList(places, out::writeVector);
        }

        @Override
        public void interpretReceivedByClient(Client client) {}

        @Override
        public void interpretReceivedByServer(Server server, Client clientSender) {}
    }

    private static PacketRegistry registry(Identifier... before) {
        var registry = new PacketRegistry();
        for (var identifier : before) registry.registerPacket(identifier, SerializablePacket.class, null, _ -> null);
        registry.registerPacket(id("talk"), Talk.class, Side.SERVER, Talk::new);
        registry.lock();
        return registry;
    }

    private static Identifier id(String name) {
        return new Identifier("test", "packet", name);
    }

    private static byte[] body(boolean compressed, int size, SerializablePacket packet) throws IOException {
        var body = new ByteArrayOutputStream();
        var out = new PacketOutput(body);
        out.writeBoolean(compressed);
        if (compressed) out.writeInt(size);
        try (var written = new PacketOutput(compressed ? new DeflaterOutputStream(out) : out)) {
            packet.write(written);
        }
        return body.toByteArray();
    }

    @Test
    void readsWhatWasWritten() throws IOException {
        var sent = new Talk("hello", new UUID(1, 2), List.of(new Vector3d(1, 2, 3)));
        var plain = body(false, 0, sent);
        for (var body : List.of(plain, body(true, plain.length - 1, sent))) {
            var read = (Talk) registry().read(Side.SERVER, 1, body, MAX_BYTES);
            assertEquals(sent.text, read.text);
            assertEquals(sent.target, read.target);
            assertEquals(sent.places, read.places);
        }
    }

    //a client may send anything at all
    @Test
    void refusesWhatIsNoPacket() throws IOException {
        var registry = registry();
        var talk = new Talk("hello", null, List.of());
        var body = body(false, 0, talk);
        assertThrows(IOException.class, () -> registry.read(Side.SERVER, 2, body, MAX_BYTES));
        assertThrows(IOException.class, () -> registry.read(Side.SERVER, -1, body, MAX_BYTES));
        assertThrows(IOException.class, () -> registry.read(Side.CLIENT, 1, body, MAX_BYTES)); //only servers receive it
        assertThrows(IOException.class, () -> registry.read(Side.SERVER, 1, new byte[] {0, 0}, MAX_BYTES)); //cut short
        assertThrows(IOException.class, () -> registry.read(Side.SERVER, 1, new byte[0], MAX_BYTES));
        var bomb = body(true, Integer.MAX_VALUE, talk);
        assertThrows(IOException.class, () -> registry.read(Side.SERVER, 1, bomb, MAX_BYTES));
        //a list longer than what is left
        var list = new ByteArrayOutputStream();
        try (var out = new PacketOutput(list)) {
            out.writeBoolean(false);
            out.writeUTF("hello");
            out.writeBoolean(false);
            out.writeInt(Integer.MAX_VALUE);
        }
        assertThrows(IOException.class, () -> registry.read(Side.SERVER, 1, list.toByteArray(), MAX_BYTES));
    }

    //mods only one side has, and ones that load in another order, mustn't mix up the rest
    @Test
    void usesTheServersOpcodes() throws IOException {
        var server = registry(id("server_only"));
        var client = registry();
        client.sync(server.getIdentifiers());
        var body = body(false, 0, new Talk("hello", null, List.of()));
        assertInstanceOf(Talk.class, server.read(Side.SERVER, 2, body, MAX_BYTES));
        assertNull(client.read(Side.CLIENT, 1, body, MAX_BYTES));
        assertTrue(client.canSend(Talk.class));
        client.sync(new PacketRegistry().getIdentifiers());
        assertFalse(client.canSend(Talk.class));
    }
}
