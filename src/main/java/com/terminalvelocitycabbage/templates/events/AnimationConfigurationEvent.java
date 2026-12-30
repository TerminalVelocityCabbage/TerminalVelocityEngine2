package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.AnimationLibrary;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimation;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimationController;
import com.terminalvelocitycabbage.engine.ecs.Entity;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.function.Function;

public class AnimationConfigurationEvent extends Event {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "animation_configuration");

    private final AnimationLibrary library;
    private final GameFileSystem files;

    // The library to fill, and where its animations and controllers are read from. A client publishes this as it starts; a server that
    // animates publishes one for a library of its own
    public AnimationConfigurationEvent(AnimationLibrary library, GameFileSystem files) {
        super(EVENT);
        this.library = library;
        this.files = files;
    }

    public GameFileSystem getFileSystem() {
        return files;
    }

    private Identifier registerTVAnimation(String namespace, String modelName, String animationName) {
        return registerTVAnimation(namespace, ResourceCategory.ANIMATION.identifierOf(namespace, modelName + "/" + animationName));
    }

    // Unless the library has it, from another controller or from the library of another side
    private Identifier registerTVAnimation(String namespace, Identifier animationResource) {
        var identifier = new Identifier(namespace, "animation", animationResource.name());
        return library.animations().contains(identifier) ? identifier : library.animations().register(identifier, TVAnimation.of(files, animationResource));
    }

    public Identifier registerTVAnimationController(String namespace, String modelName, String controllerName) {
        return registerTVAnimationController(namespace, ResourceCategory.ANIMATION_CONTROLLER.identifierOf(namespace, modelName + "/" + controllerName));
    }

    public Identifier registerTVAnimationController(String namespace, Identifier controllerResource) {
        TVAnimationController controller = TVAnimationController.of(files, controllerResource, library.manager());
        // Register referenced animations
        for (TVAnimationController.TVAnimationControllerAnimation anim : controller.animations().values()) {
            Identifier animId = Identifier.fromString(anim.animation(), ResourceCategory.ANIMATION.name());
            registerTVAnimation(namespace, animId);
        }
        return library.controllers().register(new Identifier(namespace, "animation_controller", controllerResource.name()), controller);
    }

    public <T> void registerVariable(String name, Class<T> type, Function<Entity, T> provider) {
        library.manager().registerVariable(name, type, provider);
    }

}
