package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.networking.PacketRegistry;
import com.terminalvelocitycabbage.engine.networking.SerializablePacket;
import com.terminalvelocitycabbage.engine.networking.Side;
import com.terminalvelocitycabbage.engine.registry.Identifier;

public class PacketRegistryEvent extends Event {

    PacketRegistry packetRegistry;

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "packet_registry");

    public PacketRegistryEvent(PacketRegistry registry) {
        super(EVENT);
        this.packetRegistry = registry;
    }

    /**
     * Registers a packet clients send
     * @param reader reads back what the packet writes: a constructor of it that takes a {@link com.terminalvelocitycabbage.engine.networking.PacketInput}
     */
    public <P extends SerializablePacket> void registerToServer(Identifier identifier, Class<P> packet, PacketRegistry.Reader<P> reader) {
        packetRegistry.registerPacket(identifier, packet, Side.SERVER, reader);
    }

    /**
     * Registers a packet the server sends
     */
    public <P extends SerializablePacket> void registerToClient(Identifier identifier, Class<P> packet, PacketRegistry.Reader<P> reader) {
        packetRegistry.registerPacket(identifier, packet, Side.CLIENT, reader);
    }

    /**
     * Registers a packet either side sends
     */
    public <P extends SerializablePacket> void registerBothWays(Identifier identifier, Class<P> packet, PacketRegistry.Reader<P> reader) {
        packetRegistry.registerPacket(identifier, packet, null, reader);
    }
}
