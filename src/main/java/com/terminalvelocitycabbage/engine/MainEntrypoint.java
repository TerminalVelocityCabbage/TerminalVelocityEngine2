package com.terminalvelocitycabbage.engine;

import com.terminalvelocitycabbage.engine.client.scene.Scene;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.tvevents.EventBus;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.ai.MemoryType;
import com.terminalvelocitycabbage.engine.graph.Routine;
import com.terminalvelocitycabbage.engine.mod.Mod;
import com.terminalvelocitycabbage.engine.networking.PacketRegistry;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.engine.scheduler.Scheduler;
import com.terminalvelocitycabbage.engine.state.StateHandler;
import com.terminalvelocitycabbage.engine.translation.Localizer;
import com.terminalvelocitycabbage.engine.util.MutableInstant;
import com.terminalvelocitycabbage.engine.util.TickManager;

public abstract class MainEntrypoint extends Entrypoint {

    //Game loop stuff
    protected final Registry<Routine> routineRegistry;
    protected final Registry<MemoryType<?>> memoryTypeRegistry;
    protected final TickManager tickManager;
    protected final Manager manager;
    protected final Scheduler scheduler; //TODO determine if it makes sense to maintain schedulers here or not, also tick & update schedulers?
    protected final MutableInstant tickClock;
    protected final StateHandler stateHandler;

    //Networking stuff
    protected final PacketRegistry packetRegistry;

    //Scope Stuff
    protected final Registry<Mod> modRegistry;

    //Resources Stuff
    protected final GameFileSystem fileSystem;

    //Scene Stuff
    protected final Registry<Scene> sceneRegistry;

    //Localizations
    protected final Localizer localizer;

    protected final EventBus eventBus;

    public MainEntrypoint(String namespace, int ticksPerSecond) {
        super(namespace);
        Thread.setDefaultUncaughtExceptionHandler(Log::uncaught); //Java only prints them, which a program without a console loses
        this.eventBus = new EventBus();
        tickManager = new TickManager(ticksPerSecond);
        manager = new Manager();
        scheduler = new Scheduler(identifierOf("scheduler", "default"), 4); //TODO expose this somehow or make it relative to available threads or something
        tickClock = MutableInstant.ofNow();
        stateHandler = new StateHandler(eventBus);
        modRegistry = new Registry<>();
        fileSystem = new GameFileSystem();
        routineRegistry = new Registry<>();
        memoryTypeRegistry = new Registry<>();
        packetRegistry = new PacketRegistry();
        sceneRegistry = new Registry<>();
        localizer = new Localizer(getFileSystem());
    }

    /**
     * The code to be executed every tick
     * This is mainly used for networking tasks, most things for clients should happen every frame
     */
    public void tick() {
    }

    @Override
    public void destroy() {
        scheduler.shutdown();
    }

    public EventBus getEventBus() {
        return eventBus;
    }

    public TickManager getTickManager() {
        return tickManager;
    }

    public Manager getManager() {
        return manager;
    }

    public Scheduler getScheduler() {
        return scheduler;
    }

    public MutableInstant getTickClock() {
        return tickClock;
    }

    public PacketRegistry getPacketRegistry() {
        return packetRegistry;
    }

    public Registry<Mod> getModRegistry() {
        return modRegistry;
    }

    public GameFileSystem getFileSystem() {
        return fileSystem;
    }

    public Registry<Scene> getSceneRegistry() {
        return sceneRegistry;
    }

    public Localizer getLocalizer() {
        return localizer;
    }

    public abstract long getDeltaTime();

    public abstract long getRuntime();

    public Registry<Routine> getRoutineRegistry() {
        return routineRegistry;
    }

    public Registry<MemoryType<?>> getMemoryTypeRegistry() {
        return memoryTypeRegistry;
    }

    public StateHandler getStateHandler() {
        return stateHandler;
    }
}
