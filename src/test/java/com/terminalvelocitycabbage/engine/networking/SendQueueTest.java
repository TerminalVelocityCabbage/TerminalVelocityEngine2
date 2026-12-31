package com.terminalvelocitycabbage.engine.networking;

import com.github.simplenet.Client;
import com.github.simplenet.Server;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class SendQueueTest {

    private static final int BULKS = 40, BULK_BYTES = 1 << 19; //far more than sockets buffer

    private abstract static class Unhandled extends SerializablePacket {

        @Override
        public void interpretReceivedByClient(Client client) {}

        @Override
        public void interpretReceivedByServer(Server server, Client client) {}
    }

    private static class Urgent extends Unhandled {

        private final String text;

        Urgent(String text) {
            this.text = text;
        }

        Urgent(PacketInput in) throws IOException {
            this(in.readUTF());
        }

        @Override
        public void write(PacketOutput out) throws IOException {
            out.writeUTF(text);
        }

        @Override
        public boolean isUrgent() {
            return true;
        }
    }

    //About a bulk packet
    private static class About extends Urgent {

        private final int number;

        About(String text, int number) {
            super(text);
            this.number = number;
        }

        About(PacketInput in) throws IOException {
            super(in);
            number = -1;
        }

        @Override
        public Object getOrderKey() {
            return number;
        }
    }

    private static class Bulk extends Unhandled {

        private final int number;

        Bulk(int number) {
            this.number = number;
        }

        Bulk(PacketInput in) throws IOException {
            number = in.readInt();
            in.readAllBytes();
        }

        @Override
        public Object getOrderKey() {
            return number;
        }

        @Override
        public void write(PacketOutput out) throws IOException {
            out.writeInt(number);
            var noise = new byte[BULK_BYTES]; //doesn't compress
            new Random(number).nextBytes(noise);
            out.write(noise);
        }
    }

    //To a client that reads nothing until all of it was sent
    @Test
    void urgentPacketsPassTheRest() throws Exception {
        var registry = new PacketRegistry();
        registry.registerPacket(new Identifier("test", "packet", "urgent"), Urgent.class, null, Urgent::new);
        registry.registerPacket(new Identifier("test", "packet", "about"), About.class, null, About::new);
        registry.registerPacket(new Identifier("test", "packet", "bulk"), Bulk.class, null, Bulk::new);
        registry.lock();
        int port;
        try (var free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        var server = new Server();
        var connected = new CompletableFuture<Client>();
        server.onConnect(connected::complete);
        server.bind("127.0.0.1", port);
        List<String> received = new ArrayList<>();
        try (var socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(20_000);
            var queue = new SendQueue(connected.get(20, TimeUnit.SECONDS), registry);
            for (int i = 0; i < BULKS; i++) queue.send(new Bulk(i));
            queue.send(new Urgent("first"));
            queue.send(new Urgent("second"));
            queue.send(new About("about last", BULKS - 1));
            queue.send(new About("about last again", BULKS - 1));
            queue.send(new About("about none", BULKS));
            assertTrue(queue.getWaiting() > BULKS / 2, "most should wait for the client to read");
            var in = new DataInputStream(socket.getInputStream());
            while (received.size() < BULKS + 5) {
                int opcode = in.readInt();
                var packet = registry.read(Side.CLIENT, opcode, in.readNBytes(in.readInt()), 1 << 24);
                received.add(packet instanceof Urgent first ? first.text : String.valueOf(((Bulk) packet).number));
            }
            assertEquals(0, queue.getWaiting());
            queue.close();
        } finally {
            server.close();
        }
        int at = received.indexOf("first");
        assertTrue(at < BULKS / 2, () -> "passed too few: " + received);
        assertEquals("second", received.get(at + 1));
        assertEquals("about none", received.get(at + 2));
        //right behind what they are about, which is last
        assertEquals(List.of(String.valueOf(BULKS - 1), "about last", "about last again"), received.subList(received.size() - 3, received.size()));
        received.removeAll(List.of("first", "second", "about none", "about last", "about last again"));
        assertEquals(IntStream.range(0, BULKS).mapToObj(String::valueOf).toList(), received, "the rest stay in order");
    }
}
