package com.terminalvelocitycabbage.templates.ecs.systems;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.AnimationControllerManager;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.AnimationLibrary;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimation;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimationController;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.ecs.System;
import com.terminalvelocitycabbage.engine.util.Easing;
import com.terminalvelocitycabbage.templates.ecs.components.AnimationControllerComponent;

public class AnimationSystem extends System {

    private AnimationLibrary library; // null for the client's
    // each animation's base target influence, in the order of its controller's animations; reused so updates allocate nothing per entity
    private float[] baseTargets = new float[0];
    private int frame; // counts updates, to spread entities updated every few frames evenly over them
    private double clock; // total frame time, in milliseconds, that each entity's update measures its time since the last from

    // What to play, for a side other than the client
    public AnimationSystem setLibrary(AnimationLibrary library) {
        this.library = library;
        return this;
    }

    public AnimationLibrary getLibrary() {
        return library == null ? ClientBase.getInstance().getAnimationLibrary() : library;
    }

    // Leaves out the time since an entity's last update, once its animations were set to where they are by now
    public void skipPendingTime(AnimationControllerComponent component) {
        component.takePendingTime(clock);
    }

    // Narrowable (see System.narrowTo): an entity outside the view isn't visited, and its next update applies all the time since
    @Override
    public void update(Manager manager, float frameTime) {
        frame++;
        clock += frameTime;
        var library = getLibrary();
        forEachWith(manager, entity -> {
            AnimationControllerComponent component = entity.getComponent(AnimationControllerComponent.class);
            if (component.getControllerIdentifier() == null) return;
            // entities updated every few frames take turns by identity hash, so they don't all land on the same frame; each update
            // applies all the time since its last, so their animations keep pace
            int interval = component.getUpdateInterval();
            if (interval <= 0 || Math.floorMod(frame + java.lang.System.identityHashCode(component), interval) != 0) return;
            float deltaTime = component.takePendingTime(clock);

            TVAnimationController controller = library.controllers().get(component.getControllerIdentifier());
            if (controller == null) return;

            AnimationControllerManager animManager = library.manager();
            animManager.setCurrentEntity(entity);

            // 1. Evaluate base target influence for each animation and find max override priority
            int maxOverridePriority = -1;
            if (baseTargets.length < controller.animations().size()) baseTargets = new float[controller.animations().size()];
            int index = 0;

            for (TVAnimationController.TVAnimationControllerAnimation anim : controller.animations().values()) {
                AnimationControllerComponent.AnimationState state = component.getAnimationStates().get(anim.animation());

                float baseTarget;
                if (anim.influence().isPresent()) {
                    baseTarget = (float) anim.influence().get().evaluate();
                } else if (anim.trigger().isPresent()) {
                    String triggerName = anim.trigger().get();
                    if (component.getActiveTriggers().contains(triggerName)) {
                        baseTarget = 1.0f;
                    } else if (state != null) {
                        baseTarget = state.getTargetInfluence();
                        if (anim.postAction().isPresent() && anim.postAction().get().equals("reset")) {
                            TVAnimation tvAnim = library.animation(anim.animation());
                            if (tvAnim != null && !tvAnim.metadata().looping() && state.getCurrentTime() >= tvAnim.metadata().duration()) {
                                baseTarget = 0.0f;
                            }
                        }
                    } else {
                        baseTarget = 0.0f;
                    }
                } else {
                    baseTarget = 1.0f;
                }
                baseTargets[index++] = baseTarget;

                // Check for override
                float currentInfluence = state == null ? 0 : state.getInfluence();
                if (baseTarget > 0 || currentInfluence > 0) {
                    if (anim.blend().isPresent() && anim.blend().get().equalsIgnoreCase("override")) { // override
                        int priority = anim.priority().orElse(1);
                        if (priority > maxOverridePriority) {
                            maxOverridePriority = priority;
                        }
                    }
                }
            }

            // 2. Process animations
            index = 0; // the same map iterated again, unmodified, so in the same order
            for (TVAnimationController.TVAnimationControllerAnimation anim : controller.animations().values()) {
                AnimationControllerComponent.AnimationState state = component.getAnimationStates().computeIfAbsent(anim.animation(), k -> new AnimationControllerComponent.AnimationState());
                if (state.getAnimation() == null) state.setAnimation(library.animation(anim.animation()));
                float nextTarget = baseTargets[index++];

                // Handle progress (overrides time)
                boolean isProgressControlled = anim.progress().isPresent();
                if (isProgressControlled) {
                    float progress = (float) anim.progress().get().evaluate();
                    TVAnimation tvAnim = state.getAnimation();
                    if (tvAnim != null) {
                        float duration = tvAnim.metadata().duration();
                        state.setCurrentTime(progress * duration);
                    }

                    // If no explicit influence is defined, we use progress to determine if it's active
                    if (anim.influence().isEmpty() && anim.trigger().isEmpty()) {
                        nextTarget = progress > 0 ? 1.0f : 0.0f;
                    }
                }

                // Apply override logic
                int priority = anim.priority().orElse(1);
                if (priority < maxOverridePriority) {
                    nextTarget = 0.0f;
                }

                // Handle trigger reset
                if (anim.trigger().isPresent() && component.getActiveTriggers().contains(anim.trigger().get())) {
                    state.setCurrentTime(0);
                }

                // Transition logic (fading)
                if (Math.abs(nextTarget - state.getLastEvaluatedTarget()) > 0.1f || (state.getInfluence() == state.getTargetInfluence() && Math.abs(nextTarget - state.getTargetInfluence()) > 0.0001f)) {
                    state.fade(state.getInfluence(), nextTarget);
                } else {
                    state.setTargetInfluence(nextTarget);
                }
                state.setLastEvaluatedTarget(nextTarget);

                // Handle Fading
                float targetInfluence = state.getTargetInfluence();
                float currentInfluence = state.getInfluence();
                if (currentInfluence != targetInfluence) {
                    float duration = targetInfluence > state.getStartInfluence() ? anim.fadeIn().orElse(0.0f) : anim.fadeOut().orElse(0.0f);
                    if (duration <= 0) {
                        currentInfluence = targetInfluence;
                    } else {
                        state.setElapsedTransitionTime(state.getElapsedTransitionTime() + (deltaTime / 1000.0f));
                        float fadingProgress = Math.min(1.0f, state.getElapsedTransitionTime() / duration);

                        Easing.Direction direction = Easing.Direction.IN_OUT;
                        Easing.Function function = Easing.Function.LINEAR;
                        if (anim.ease().isPresent()) {
                            function = Easing.Function.fromString(anim.ease().get());
                        }

                        // Use the easing function to define the transition
                        float easedProgress = Easing.ease(direction, function, fadingProgress);
                        currentInfluence = state.getStartInfluence() + (targetInfluence - state.getStartInfluence()) * easedProgress;
                    }
                }
                state.setInfluence(currentInfluence);

                // Evaluate speed and update time (only if NOT progress-controlled)
                if (!isProgressControlled) {
                    if (anim.speed().isPresent()) {
                        state.setSpeed((float) anim.speed().get().evaluate());
                    }
                    state.setCurrentTime(state.getCurrentTime() + (deltaTime / 1000.0f) * state.getSpeed());
                }
            }

            // Clear triggers after processing
            component.getActiveTriggers().clear();
        }, AnimationControllerComponent.class);
    }
}
