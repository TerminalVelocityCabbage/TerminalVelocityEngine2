package com.terminalvelocitycabbage.engine.client;

import com.github.simplenet.Client;
import com.terminalvelocitycabbage.engine.MainEntrypoint;
import com.terminalvelocitycabbage.engine.client.input.InputHandler;
import com.terminalvelocitycabbage.engine.client.particle.ParticleManager;
import com.terminalvelocitycabbage.engine.client.renderer.Font;
import com.terminalvelocitycabbage.engine.client.renderer.RenderGraph;
import com.terminalvelocitycabbage.engine.client.renderer.materials.TextureCache;
import com.terminalvelocitycabbage.engine.client.renderer.model.Mesh;
import com.terminalvelocitycabbage.engine.client.renderer.model.Model;
import com.terminalvelocitycabbage.engine.client.renderer.model.ModelConfig;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.AnimationControllerManager;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.AnimationLibrary;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimation;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimationController;
import com.terminalvelocitycabbage.engine.client.sound.SoundDeviceManager;
import com.terminalvelocitycabbage.engine.client.sound.SoundManager;
import com.terminalvelocitycabbage.engine.client.ui.UIInput;
import com.terminalvelocitycabbage.engine.client.window.InputCallbackListener;
import com.terminalvelocitycabbage.engine.client.window.WindowManager;
import com.terminalvelocitycabbage.engine.command.CommandDispatcher;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.mod.ModLoader;
import com.terminalvelocitycabbage.engine.networking.NetworkedSide;
import com.terminalvelocitycabbage.engine.networking.SerializablePacket;
import com.terminalvelocitycabbage.engine.networking.Side;
import com.terminalvelocitycabbage.engine.networking.SyncPacketRegistryPacket;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.engine.util.TickManager;
import com.terminalvelocitycabbage.templates.events.*;

import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Path;
import java.util.List;

public abstract class ClientBase extends MainEntrypoint implements NetworkedSide {

    //A singleton to represent the client for this program
    private static ClientBase instance;

    //Game loop stuff
    private final WindowManager windowManager;
    private final Registry<RenderGraph> renderGraphRegistry;
    private final Registry<Font> fontRegistry;
    private final ParticleManager particleManager;
    private final SoundManager soundManager;
    private final SoundDeviceManager soundDeviceManager;

    //Scene stuff
    protected final Registry<Mesh> meshRegistry;
    protected final Registry<TVAnimation> tvAnimationRegistry;
    protected final Registry<TVAnimationController> tvAnimationControllerRegistry;
    protected final Registry<ModelConfig> modelConfigRegistry;
    protected final Registry<Model> modelRegistry;
    protected final AnimationControllerManager animationControllerManager;
    protected final AnimationLibrary animationLibrary; // the three above
    protected TextureCache textureCache;

    //Networking stuff
    private volatile Client client; //the current connection's, replaced by each connect

    //Input stuff
    private final InputHandler inputHandler;
    private final InputCallbackListener inputCallbackListener;
    private final TickManager inputTickManager;

    //Commands typed by the player, registered through CommandRegistrationEvent
    private final CommandDispatcher commandDispatcher = new CommandDispatcher();

    //UI stuff
    private final UIInput uiInput = new UIInput();
    private long nvgContext;

    public ClientBase(String namespace, int ticksPerSecond) {
        super(namespace, ticksPerSecond);
        instance = this;
        inputTickManager = new TickManager(200); //TODO verify if 200hz input polling is good
        windowManager = new WindowManager();
        renderGraphRegistry = new Registry<>();
        fontRegistry = new Registry<>();
        particleManager = new ParticleManager(new Registry<>());
        soundManager = new SoundManager();
        soundDeviceManager = new SoundDeviceManager();
        inputHandler = new InputHandler();
        inputCallbackListener = new InputCallbackListener();
        meshRegistry = new Registry<>();
        tvAnimationRegistry = new Registry<>();
        tvAnimationControllerRegistry = new Registry<>();
        modelConfigRegistry = new Registry<>();
        modelRegistry = new Registry<>();
        animationControllerManager = new AnimationControllerManager();
        animationLibrary = new AnimationLibrary(tvAnimationRegistry, tvAnimationControllerRegistry, animationControllerManager);
        client = new Client();
    }

    /**
     * Gets the singleton instance of this client
     * @return this client instance
     */
    public static ClientBase getInstance() {
        return instance;
    }

    /**
     * Starts this client program
     */
    public void start() {
        try {
            registerEventListeners(eventBus);
            ModLoader.loadAndRegisterMods(this, Side.CLIENT, modRegistry);
            eventBus.publish(new PacketRegistryEvent(getPacketRegistry())).now();
            getPacketRegistry().lock();
            init();
        } catch (RuntimeException | Error e) {
            Log.uncaught(Thread.currentThread(), e);
            //A packaged game has no console, and its launcher would only say that it failed. tinyfd refuses quotes
            var log = Path.of("logs", "latest.log").toAbsolutePath().toString().replaceAll("[\"'`]", "?");
            TinyFileDialogs.tinyfd_messageBox(getNamespace(), "The game could not start. What went wrong is in\n" + log, "ok", "error", 1);
            System.exit(1);
        }
        run();
        destroy();
    }

    @Override
    public void init() {
        eventBus.publish(new ResourceCategoryRegistrationEvent(fileSystem.getResourceCategoryRegistry())).now();
        eventBus.publish(new ResourceSourceRegistrationEvent(fileSystem.getSourceRegistry(), getInstance())).now();
        animationControllerManager.init(eventBus);
        fileSystem.init();
        eventBus.publish(new GameStateRegistrationEvent(stateHandler)).now();
        eventBus.publish(new InputHandlerRegistrationEvent(inputHandler)).now();
        eventBus.publish(new CommandRegistrationEvent(commandDispatcher)).now();
        eventBus.publish(new EntityComponentRegistrationEvent(manager)).now();
        eventBus.publish(new EntitySystemRegistrationEvent(manager)).now();
        eventBus.publish(new MemoryTypeRegistrationEvent(memoryTypeRegistry, manager)).now();
        eventBus.publish(new RoutineRegistrationEvent(routineRegistry, manager, fileSystem)).now();
        var configureTexturesEvent = new ConfigureTexturesEvent(fileSystem);
        eventBus.publish(configureTexturesEvent).now();
        textureCache = new TextureCache(configureTexturesEvent.getTexturesToCompileToAtlas(), configureTexturesEvent.getSingleTextures(),
                configureTexturesEvent.getTexturesToCompileToArray(), configureTexturesEvent.getTextureArrayConfigs());
        eventBus.publish(new ParticleEffectRegistrationEvent(particleManager.getEffects())).now();
        eventBus.publish(new RendererRegistrationEvent(renderGraphRegistry)).now();
        eventBus.publish(new FontRegistrationEvent(fontRegistry)).now();
        eventBus.publish(new SceneRegistrationEvent(sceneRegistry, fileSystem, routineRegistry)).now();
        eventBus.publish(new AnimationConfigurationEvent(animationLibrary, fileSystem)).now();
        eventBus.publish(new MeshRegistrationEvent(meshRegistry)).now();
        eventBus.publish(new ModelConfigRegistrationEvent(modelConfigRegistry, meshRegistry)).now();
        soundDeviceManager.init();
        eventBus.publish(new SoundRegistrationEvent(soundManager)).now();
        eventBus.publish(new EntityTemplateRegistrationEvent(manager, fileSystem)).now();
        eventBus.publish(new LocalizedTextKeyRegistrationEvent(localizer.getTranslationRegistry())).now();
        localizer.init();
        modRegistry.getRegistryContents().values().forEach(mod -> mod.getEntrypoint().init());
        windowManager.init();
    }

    /**
     * Connects to a server, blocking until it answers or 30 seconds pass. Can be called again once disconnected
     */
    public void connect(String address, int port) {
        //A socket client can't be used again once it closed, which it also does when it fails to connect
        client = new Client();
        client.onConnect(this::onConnect);
        client.preDisconnect(this::onPreDisconnect);
        client.postDisconnect(this::onDisconnected);
        client.connect(address, port);
    }

    public void disconnect() {
        client.close();
    }

    public void onConnect() {

        var client = this.client; //the callbacks below belong to this connection, not one made later

        //create a packet decoder callback, this automatically decodes incoming SerializablePackets and executes them.
        getPacketRegistry().listen(client, Side.CLIENT, getMaxPacketBytes(), packet -> packet.interpretReceivedByClient(client));

        //Send a packet to the server requesting the Packet Registry opcodes
        sendPacket(new SyncPacketRegistryPacket(List.of()));
    }

    /**
     * Sends a packet to the server, unless it doesn't know that kind, as when it lacks the mod it is from
     */
    public void sendPacket(SerializablePacket packet) {
        if (getPacketRegistry().canSend(packet.getClass())) getPacketRegistry().pack(packet).queueAndFlush(client);
        else Log.warn("The server doesn't know " + packet.getClass().getName() + ", so it wasn't sent");
    }

    /**
     * @return the most bytes a packet from the server may take. The connection is closed at one that takes more
     */
    protected int getMaxPacketBytes() {
        return 1 << 24;
    }

    /**
     * Called on a network thread once the server's packet opcodes are synced after connecting: the earliest point this
     * client can send packets other than the sync request
     */
    public void onPacketRegistrySynced() {
        //...
    }

    public void onPreDisconnect() {
        //...
    }

    public void onDisconnected() {
        //...
    }

    /**
     * initializes the game loop
     */
    private void run() {

        //Make sure the first frame has a somewhat valid deltatime
        tickClock.now();

        //Start the logic loop
        while (!windowManager.loop()) {
            update();
        }
    }

    /**
     * The code to be executed every logic frame. NOT every renderer frame, that is handled by each window.
     */
    public void update() {
        //Update the tick timer
        tickClock.now();
        //Update the input handlers for use in game logic
        inputTickManager.update();
        while (inputTickManager.hasTick()) {
            inputHandler.update(getWindowManager().getFocusedWindow(), getWindowManager().getMousedOverWindow(), getDeltaTime());
            inputCallbackListener.reset();
        }
        //update the tick manager for game logic
        tickManager.update();
        while (tickManager.hasTick()) {
            tick();
        }
        //update the scheduler
        scheduler.update();
    }

    @Override
    public void destroy() {
        try {
            windowManager.destroy();
            modRegistry.getRegistryContents().values().forEach(mod -> mod.getEntrypoint().destroy());
            soundManager.cleanup();
            soundDeviceManager.cleanup();
        } finally {
            super.destroy(); //shuts the scheduler's pools down, as their threads would keep the JVM alive
        }
    }

    public Registry<RenderGraph> getRenderGraphRegistry() {
        return renderGraphRegistry;
    }

    public Registry<Font> getFontRegistry() {
        return fontRegistry;
    }

    public WindowManager getWindowManager() {
        return windowManager;
    }

    public InputCallbackListener getInputCallbackListener() {
        return inputCallbackListener;
    }

    public InputHandler getInputHandler() {
        return inputHandler;
    }

    public CommandDispatcher getCommandDispatcher() {
        return commandDispatcher;
    }

    public UIInput getUIInput() {
        return uiInput;
    }

    public long getNvgContext() {
        return nvgContext;
    }

    public void setNvgContext(long nvgContext) {
        this.nvgContext = nvgContext;
    }

    public Registry<Mesh> getMeshRegistry() {
        return meshRegistry;
    }


    public Registry<TVAnimation> getTvAnimationRegistry() {
        return tvAnimationRegistry;
    }

    public Registry<TVAnimationController> getTvAnimationControllerRegistry() {
        return tvAnimationControllerRegistry;
    }

    public Registry<Model> getModelRegistry() {
        return modelRegistry;
    }

    public Registry<ModelConfig> getModelConfigRegistry() {
        return modelConfigRegistry;
    }

    // What AnimationSystem plays on the client
    public AnimationLibrary getAnimationLibrary() {
        return animationLibrary;
    }

    public AnimationControllerManager getAnimationControllerManager() {
        return animationControllerManager;
    }

    public TextureCache getTextureCache() {
        return textureCache;
    }

    public ParticleManager getParticleManager() {
        return particleManager;
    }

    public SoundManager getSoundManager() {
        return soundManager;
    }

    @Override
    public long getRuntime() {
        return getWindowManager().runtime(getWindowManager().getFocusedWindow());
    }

    @Override
    public long getDeltaTime() {
        if (getWindowManager().getFocusedWindow() == -1) return 0;
        return getWindowManager().deltaTime(getWindowManager().getFocusedWindow());
    }
}
