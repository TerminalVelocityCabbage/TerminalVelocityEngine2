package com.terminalvelocitycabbage.engine.networking;

import com.github.simplenet.Client;
import com.terminalvelocitycabbage.engine.debug.Log;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Semaphore;

/**
 * What waits to be sent over one connection: urgent packets ({@link SerializablePacket#isUrgent}) first, then the rest, each in the
 * order they were sent. An urgent one waits behind the rest that are about the same thing ({@link SerializablePacket#getOrderKey}).
 * Writes and compresses them on a thread of its own, so packets mustn't change once sent.
 * Hands the socket one at a time rather than using SimpleNet's own queue, which would take everything at once and leave nothing here
 * for an urgent packet to pass. So nothing else may write to the connection: no {@code queueAndFlush}
 */
public class SendQueue {

    private final Client connection;
    private final PacketRegistry registry;
    private final Queue<SerializablePacket> urgent = new ConcurrentLinkedQueue<>(), rest = new ConcurrentLinkedQueue<>();
    //How many packets in rest have each order key, which urgent ones with it mustn't pass
    private final Map<Object, Integer> held = new ConcurrentHashMap<>();
    private final Semaphore waiting = new Semaphore(0); //a permit for each packet in either
    private final Thread thread;
    private volatile boolean closed;

    public SendQueue(Client connection, PacketRegistry registry) {
        this.connection = connection;
        this.registry = registry;
        thread = Thread.ofVirtual().name("Send queue").start(this::run);
    }

    /**
     * Queues a packet, from any thread. Drops one the other side doesn't know, as when it lacks the mod it is from, and any once closed
     */
    public void send(SerializablePacket packet) {
        if (closed || !registry.canSend(packet.getClass())) return;
        var key = packet.getOrderKey();
        if (packet.isUrgent() && (key == null || !held.containsKey(key))) urgent.add(packet);
        else {
            if (key != null) held.merge(key, 1, Integer::sum); //before it can be taken
            rest.add(packet);
        }
        waiting.release();
    }

    /**
     * @return how many packets wait to be sent, from any thread, so a sender can hold back bulk that later packets would wait behind
     */
    public int getWaiting() {
        return waiting.availablePermits();
    }

    /**
     * Drops what is left, once the connection closed. From any thread
     */
    public void close() {
        closed = true;
        thread.interrupt();
    }

    private void run() {
        try {
            while (!closed) {
                waiting.acquire();
                var packet = urgent.poll();
                if (packet == null) {
                    packet = rest.poll();
                    //from here on it is sent before anything still to come
                    if (packet.getOrderKey() != null) held.computeIfPresent(packet.getOrderKey(), (_, count) -> count == 1 ? null : count - 1);
                }
                ByteBuffer bytes;
                try {
                    bytes = pack(packet);
                } catch (RuntimeException e) { //a mod's packet may fail to write, which shouldn't stop the others
                    Log.error("Can't send a " + packet.getClass().getName() + ": " + e);
                    continue;
                }
                //each waits until the socket took some of it
                while (bytes.hasRemaining()) connection.getChannel().write(bytes).get();
            }
        } catch (InterruptedException e) {
            //closed
        } catch (ExecutionException e) { //the connection broke
            closed = true;
            connection.close();
        }
    }

    private ByteBuffer pack(SerializablePacket packet) {
        var packed = registry.pack(packet);
        var bytes = ByteBuffer.allocate(packed.getSize());
        packed.getQueue().forEach(part -> part.accept(bytes));
        return bytes.flip();
    }
}
