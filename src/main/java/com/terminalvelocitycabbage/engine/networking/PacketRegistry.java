package com.terminalvelocitycabbage.engine.networking;

import com.github.simplenet.Client;
import com.github.simplenet.packet.Packet;
import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The packets a side knows, by identifier, and the opcodes they are sent under, which the server decides and tells its clients.
 * On the wire a packet is its opcode, the size of the rest, a byte that says whether that is compressed (then its full size
 * follows), and what the packet wrote
 */
public class PacketRegistry {

    /**
     * Makes a packet of what {@link SerializablePacket#write} wrote. A constructor that takes a {@link PacketInput} is one
     */
    public interface Reader<P extends SerializablePacket> {
        P read(PacketInput in) throws IOException;
    }

    //receiver is null for a packet either side may send
    private record Type(Identifier identifier, Side receiver, Reader<?> reader) {}

    private static final int COMPRESSED_FROM = 256; //bytes, below which compressing saves next to nothing

    private final Map<Class<? extends SerializablePacket>, Type> types = new LinkedHashMap<>();
    //Replaced whole by sync, as network threads read them
    private volatile Map<Class<?>, Integer> opcodes = Map.of();
    private volatile List<Type> byOpcode = List.of();
    //Whether more packets may be registered, which would leave the server's and clients' opcodes different
    private boolean locked;

    public PacketRegistry() {
        //Every packet registry's first packet is to be that which syncs this registry
        registerPacket(TerminalVelocityEngine.identifierOf("packet", "sync_packet_registry"), SyncPacketRegistryPacket.class, null, SyncPacketRegistryPacket::new);
        sync(List.of(types.get(SyncPacketRegistryPacket.class).identifier()));
    }

    /**
     * Registers a packet
     * @param identifier what the server and its clients know it by
     * @param packet the packet's class
     * @param receiver the side that may be sent it, or null for both. The other refuses it, so it needn't expect any from there
     * @param reader reads back what the packet writes
     */
    public <P extends SerializablePacket> void registerPacket(Identifier identifier, Class<P> packet, Side receiver, Reader<P> reader) {
        if (locked) Log.crash("Packet " + identifier + " was registered too late. Register packets in PacketRegistryEvent");
        if (types.values().stream().anyMatch(type -> type.identifier().equals(identifier)) || types.containsKey(packet)) Log.crash("Packet " + identifier + " is registered twice");
        types.put(packet, new Type(identifier, receiver, reader));
    }

    /**
     * Locks this packet registry, which on the server also gives every packet its opcode
     * Game developers should not call this method, it is for engine use only and will be automatically locked for you.
     */
    public void lock() {
        locked = true;
        sync(getIdentifiers());
    }

    /**
     * @return every registered packet's identifier, in opcode order on the server
     */
    public List<Identifier> getIdentifiers() {
        return types.values().stream().map(Type::identifier).toList();
    }

    /**
     * Uses a server's opcodes: the index of each identifier. Replaces those of the server it was synced to before. Packets only one side
     * has, as of a mod the other lacks, can't be sent and are ignored when received
     */
    public void sync(List<Identifier> identifiers) {
        Map<Class<?>, Integer> opcodes = new HashMap<>();
        List<Type> byOpcode = new ArrayList<>();
        for (var identifier : identifiers) {
            var known = types.entrySet().stream().filter(entry -> entry.getValue().identifier().equals(identifier)).findFirst().orElse(null);
            if (known != null) opcodes.put(known.getKey(), byOpcode.size());
            else Log.warn("The server sends " + identifier + " packets, which nothing here registered. They are ignored");
            byOpcode.add(known == null ? null : known.getValue());
        }
        this.byOpcode = byOpcode;
        this.opcodes = opcodes;
    }

    /**
     * @return whether the other side knows this kind of packet too, so it can be sent
     */
    public boolean canSend(Class<? extends SerializablePacket> packet) {
        return opcodes.containsKey(packet);
    }

    /**
     * Writes a packet for sending
     */
    public Packet pack(SerializablePacket packet) {
        var opcode = opcodes.get(packet.getClass());
        if (opcode == null) throw new IllegalStateException(packet.getClass().getName() + " isn't registered on both sides, so it can't be sent");
        try {
            var written = new ByteArrayOutputStream();
            packet.write(new PacketOutput(written));
            var body = new ByteArrayOutputStream();
            var out = new PacketOutput(body);
            boolean compress = written.size() >= COMPRESSED_FROM;
            out.writeBoolean(compress);
            if (!compress) written.writeTo(out);
            else {
                out.writeInt(written.size());
                try (var deflater = new Deflater(Deflater.BEST_SPEED); var deflated = new DeflaterOutputStream(out, deflater)) {
                    written.writeTo(deflated);
                }
            }
            return Packet.builder().putInt(opcode).putInt(body.size()).putBytes(body.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("Can't write a " + packet.getClass().getName(), e);
        }
    }

    /**
     * Reads the body of a packet, which may hold anything
     * @param side the side reading it
     * @param maxBytes the most it may take uncompressed
     * @return the packet, or null for one this side doesn't have
     * @throws IOException if it isn't a packet this side receives
     */
    public SerializablePacket read(Side side, int opcode, byte[] body, int maxBytes) throws IOException {
        if (opcode < 0 || opcode >= byOpcode.size()) throw new IOException("there is no packet with opcode " + opcode);
        var type = byOpcode.get(opcode);
        if (type == null) return null;
        if (type.receiver() != null && type.receiver() != side) throw new IOException("only the " + type.receiver() + " receives " + type.identifier());
        var in = new PacketInput(body);
        byte[] written;
        if (!in.readBoolean()) written = in.readAllBytes();
        else {
            int size = in.readInt();
            if (size < 0 || size > maxBytes) throw new IOException(type.identifier() + " of " + size + " bytes, with at most " + maxBytes + " allowed");
            try (var inflated = new InflaterInputStream(new ByteArrayInputStream(in.readAllBytes()))) {
                written = inflated.readNBytes(size); //never more, whatever it would inflate to
            }
        }
        try {
            return type.reader().read(new PacketInput(written));
        } catch (RuntimeException e) { //identifiers and enums that aren't any, and whatever a mod's reader runs into
            throw new IOException("a broken " + type.identifier() + ": " + e, e);
        }
    }

    /**
     * Hands every packet that arrives over a connection to a handler, on a network thread. Closes the connection at the first that can't be read
     * @param side the side listening
     * @param maxBytes the most a packet may take, compressed or not
     */
    public void listen(Client connection, Side side, int maxBytes, Consumer<SerializablePacket> handler) {
        connection.readIntAlways(opcode -> connection.readInt(size -> {
            if (size < 1 || size > maxBytes) refuse(connection, "a packet of " + size + " bytes, with at most " + maxBytes + " allowed");
            else connection.readBytes(size, body -> {
                try {
                    var packet = read(side, opcode, body, maxBytes);
                    if (packet != null) handler.accept(packet);
                } catch (IOException e) {
                    refuse(connection, e.getMessage());
                }
            });
        }));
    }

    private static void refuse(Client connection, String reason) {
        Log.warn("Closing a connection that sent " + reason);
        connection.close();
    }
}
