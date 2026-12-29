package com.terminalvelocitycabbage.engine.client.renderer.model.formats;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// The animations and controllers one side plays, and what its controllers' expressions read. A client has its own (ClientBase.getAnimationLibrary);
// a server that animates makes one, as the manager holds the entity being evaluated, so two threads can't share it
public record AnimationLibrary(Registry<TVAnimation> animations, Registry<TVAnimationController> controllers, AnimationControllerManager manager) {

    // Animation names as controllers hold them, parsed once
    private static final Map<String, Identifier> ANIMATION_IDENTIFIERS = new ConcurrentHashMap<>();

    public AnimationLibrary() {
        this(new Registry<>(), new Registry<>(), new AnimationControllerManager());
    }

    // The registered animation named as a controller names it, or null
    public TVAnimation animation(String name) {
        return animations.get(ANIMATION_IDENTIFIERS.computeIfAbsent(name, n -> Identifier.fromString(n, "animation")));
    }
}
