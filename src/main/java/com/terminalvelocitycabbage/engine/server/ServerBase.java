package com.terminalvelocitycabbage.engine.server;

import com.github.simplenet.Client;
import com.github.simplenet.Server;
import com.terminalvelocitycabbage.engine.MainEntrypoint;
import com.terminalvelocitycabbage.engine.command.CommandDispatcher;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.mod.ModLoader;
import com.terminalvelocitycabbage.engine.networking.NetworkedSide;
import com.terminalvelocitycabbage.engine.networking.SendQueue;
import com.terminalvelocitycabbage.engine.networking.SerializablePacket;
import com.terminalvelocitycabbage.engine.networking.Side;
import com.terminalvelocitycabbage.templates.events.*;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
    //What waits to be sent to each connected client
    private final Map<Client, SendQueue> sendQueues = new ConcurrentHashMap<>();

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
     * Starts this server program. If its loop throws, the server is still destroyed first, so it can save what it holds
     */
    public void start() {
        registerEventListeners(eventBus);
        ModLoader.loadAndRegisterMods(this, Side.SERVER, modRegistry);
        eventBus.publish(new PacketRegistryEvent(getPacketRegistry())).now();
        getPacketRegistry().lock();
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.PRE_INIT, server)).now();
        getInstance().init();
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.INIT, server)).now();
        try {
            getInstance().run();
        } catch (RuntimeException | Error e) {
            Log.error("The server stopped because of an error", stackTrace(e));
            throw e;
        } finally {
            eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.STOPPING, server)).now();
            getInstance().destroy();
        }
        eventBus.publish(new ServerLifecycleEvent(ServerLifecycleEvent.STOPPED, server)).now();
    }

    private static String stackTrace(Throwable throwable) {
        var trace = new StringWriter();
        throwable.printStackTrace(new PrintWriter(trace));
        return trace.toString();
    }

    @Override
    public void init() {

        tickClock.now();

        server = new Server();

        server.onConnect(client -> {
            //Even if it never says anything, as this tells whether someone who can't join got as far as this server
            var from = remoteAddress(client);
            Log.info("Connection from " + from);
            var queue = new SendQueue(client, getPacketRegistry());
            sendQueues.put(client, queue); //before anything it sends could be answered
            client.postDisconnect(() -> {
                sendQueues.remove(client);
                queue.close();
                Log.info("Connection from " + from + " closed");
            });
            getPacketRegistry().listen(client, Side.SERVER, getMaxPacketBytes(), packet -> packet.interpretReceivedByServer(server, client));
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

    private static String remoteAddress(Client client) {
        try {
            return String.valueOf(client.getChannel().getRemoteAddress());
        } catch (IOException e) {
            return "an unknown address"; //it closed already
        }
    }

    /**
     * initializes the game loop
     */
    private void run() {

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
     * Sends a packet to a client, from any thread, after those sent to it before unless it is urgent ({@link SerializablePacket#isUrgent}).
     * It is written later, on another thread, so it mustn't change anymore. Does nothing if the client disconnected or doesn't know that
     * kind of packet, as when it lacks the mod it is from
     */
    public void sendPacket(Client client, SerializablePacket packet) {
        var queue = sendQueues.get(client);
        if (queue != null) queue.send(packet);
    }

    /**
     * @return how many packets wait to be sent to a client, from any thread, or 0 if it disconnected
     */
    public int getWaitingPackets(Client client) {
        var queue = sendQueues.get(client);
        return queue == null ? 0 : queue.getWaiting();
    }

    /**
     * @return the most bytes a packet from a client may take. One that sends more is disconnected
     */
    protected int getMaxPacketBytes() {
        return 1 << 16;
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
