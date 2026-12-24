package com.terminalvelocitycabbage.engine.networking;

import com.github.simplenet.Client;
import com.github.simplenet.Server;
import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.server.ServerBase;

import java.io.IOException;
import java.util.List;

/**
 * Asks the server for its opcodes, empty, and answers with them: every packet's identifier in opcode order
 */
public class SyncPacketRegistryPacket extends SerializablePacket {

    private final List<Identifier> identifiers;

    public SyncPacketRegistryPacket(List<Identifier> identifiers) {
        this.identifiers = identifiers;
    }

    public SyncPacketRegistryPacket(PacketInput in) throws IOException {
        this(in.readList(in::readIdentifier));
    }

    @Override
    public void write(PacketOutput out) throws IOException {
        out.writeList(identifiers, out::writeIdentifier);
    }

    @Override
    public void interpretReceivedByServer(Server server, Client client) {
        var registry = ServerBase.getInstance().getPacketRegistry();
        registry.pack(new SyncPacketRegistryPacket(registry.getIdentifiers())).queueAndFlush(client);
    }

    @Override
    public void interpretReceivedByClient(Client clientSender) {
        ClientBase.getInstance().getPacketRegistry().sync(identifiers);
        ClientBase.getInstance().onPacketRegistrySynced();
    }
}
