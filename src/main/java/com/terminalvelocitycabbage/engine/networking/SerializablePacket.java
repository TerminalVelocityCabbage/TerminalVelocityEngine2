package com.terminalvelocitycabbage.engine.networking;

import com.github.simplenet.Client;
import com.github.simplenet.Server;

import java.io.IOException;

/**
 * Something one side tells the other, registered in {@link com.terminalvelocitycabbage.templates.events.PacketRegistryEvent} with
 * an identifier, the side that receives it and how to read back what it writes
 */
public abstract class SerializablePacket {

    /**
     * Writes what the reader this packet is registered with reads, in the same order
     */
    public abstract void write(PacketOutput out) throws IOException;

    public abstract void interpretReceivedByClient(Client client);

    public abstract void interpretReceivedByServer(Server server, Client clientSender);
}
