package com.terminalvelocitycabbage.engine.server;

import com.github.simplenet.Server;
import com.terminalvelocitycabbage.engine.MainEntrypoint;
import com.terminalvelocitycabbage.engine.command.CommandDispatcher;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.mod.ModLoader;
import com.terminalvelocitycabbage.engine.networking.NetworkedSide;
import com.terminalvelocitycabbage.engine.networking.SerializablePacket;
import com.terminalvelocitycabbage.engine.networking.Side;
import com.terminalvelocitycabbage.templates.events.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.concurrent.locks.LockSupport;

public abstract class ServerBase extends MainEntrypoint implements NetworkedSide {

    //A singleton to represent the server for this program
    private static ServerBase instance;

    //A boolean that controls whether this server's loop should stop; volatile since stop() may come from another thread
    private volatile boolean shouldStop;

    //Networking stuff
    private Server server;
    private String address;
    private int port;
    private boolean bound;

    //Commands run by this server, registered through CommandRegistrationEvent
    private final CommandDispatcher commandDispatcher = new CommandDispatcher();

    //Time
    long deltaTime;
    protected long runtime;

    public ServerBase(String namespace, int ticksPerSecond) {
        super(namespace, ticksPerSecond);
        instance = this;
    }

    /**
     * Starts this server program
     */
    public void start() {
        registerEventListeners(eventBus);
        ModLoader.loadAndRegisterMods(this, Side.SERVER, modRegistry);
        eventBus.publish(new PacketRegistryEvent(getPacketRegistry())).now();
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.PRE_INIT, server)).now();
        getInstance().init();
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.INIT, server)).now();
        getInstance().run();
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.STOPPING, server)).now();
        getInstance().destroy();
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.STOPPED, server)).now();
    }

    @Override
    public void init() {

        tickClock.now();

        server = new Server();

        server.onConnect(client -> {
            //Read packets and dispatch events based on opcode
            client.readIntAlways(opcode -> {
                client.readInt(bytesSize -> {
                    client.readBytes(bytesSize, bytes -> {
                        try (ByteArrayInputStream bis = new ByteArrayInputStream(bytes); ObjectInputStream ois = new ObjectInputStream(bis)) {
                            SerializablePacket received = (SerializablePacket) ois.readObject();
                            received.interpretReceivedByServer(server, client);
                        } catch (IOException | ClassNotFoundException e) {
                            throw new RuntimeException(e);
                        }
                    });
                });
            });
        });

        //The side-agnostic registrations, in ClientBase's order, so common game code registers the same way on both sides
        eventBus.publish(new ResourceCategoryRegistrationEvent(fileSystem.getResourceCategoryRegistry())).now();
        eventBus.publish(new ResourceSourceRegistrationEvent(fileSystem.getSourceRegistry(), getInstance())).now();
        fileSystem.init();
        eventBus.publish(new GameStateRegistrationEvent(stateHandler)).now();
        eventBus.publish(new CommandRegistrationEvent(commandDispatcher)).now();
        eventBus.publish(new EntityComponentRegistrationEvent(manager)).now();
        eventBus.publish(new EntitySystemRegistrationEvent(manager)).now();
        eventBus.publish(new MemoryTypeRegistrationEvent(memoryTypeRegistry, manager)).now();
        eventBus.publish(new RoutineRegistrationEvent(routineRegistry, manager, fileSystem)).now();
        eventBus.publish(new EntityTemplateRegistrationEvent(manager, fileSystem)).now();
        eventBus.publish(new LocalizedTextKeyRegistrationEvent(localizer.getTranslationRegistry())).now();
        localizer.init();

        modRegistry.getRegistryContents().values().forEach(mod -> mod.getEntrypoint().init());
    }

    /**
     * initializes the game loop
     */
    private void run() {

        //There should be no more packets registered to this packet registry after the game has been initialized
        getPacketRegistry().lock();

        //Establish connection
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.PRE_BIND, server)).now();
        bind();

        //Dispatch started event
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.STARTED, server)).now();

        //As long as the server should run we run it
        while (!shouldStop) {
            deltaTime = tickClock.getDeltaTime();
            runtime += deltaTime;
            //Adds the current elapsed time to the tick manager
            tickManager.update();
            //Execute all remaining ticks
            while (tickManager.hasTick()) {
                tick();
            }
            //Run due scheduled tasks and async continuations, as ClientBase does every update
            scheduler.update();
            //Wait a millisecond between checks instead of spinning a core at full load
            LockSupport.parkNanos(1_000_000);
        }
    }

    public void bind() {
        //Bind this server to the network first
        server.bind(address, port);
        bound = true;
        Log.info("Server bound to: " + address + ":" + port);
    }

    @Override
    public void destroy() {
        //An unbound server never created its socket group, so closing it would throw
        if (bound) server.close();
        modRegistry.getRegistryContents().values().forEach(mod -> mod.getEntrypoint().destroy());
        super.destroy(); //shuts the scheduler's pools down, so their threads don't keep the JVM alive
    }

    /**
     * @return whether this server bound to a network address; false for one whose bind() was overridden to stay local
     */
    public boolean isBound() {
        return bound;
    }

    /**
     * Gets the singleton instance of this server
     * @return This server instance
     */
    public static ServerBase getInstance() {
        return instance;
    }

    /**
     * Marks this server as ready to stop
     */
    public void stop() {
        shouldStop = true;
    }

    public CommandDispatcher getCommandDispatcher() {
        return commandDispatcher;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getAddress() {
        return address;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public int getPort() {
        return port;
    }

    @Override
    public long getRuntime() {
        return runtime;
    }

    @Override
    public long getDeltaTime() {
        return deltaTime;
    }
}
