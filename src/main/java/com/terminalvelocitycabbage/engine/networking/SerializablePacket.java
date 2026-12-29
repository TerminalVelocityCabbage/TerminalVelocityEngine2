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

    /**
     * @return whether a server sends it before everything waiting that isn't urgent, such as a world's terrain. Only for packets that
     * mean the same without those: one about a thing has to stay behind the packet that brings it, see {@link #getOrderKey}.
     * Urgent ones keep their order
     */
    public boolean isUrgent() {
        return false;
    }

    /**
     * @return what this packet is about, or null. An urgent one stays behind those waiting with an equal key, urgent or not: a change to
     * a thing passes everything but the packet that brings the thing itself
     */
    public Object getOrderKey() {
        return null;
    }

    public abstract void interpretReceivedByClient(Client client);

    public abstract void interpretReceivedByServer(Server server, Client clientSender);
}
