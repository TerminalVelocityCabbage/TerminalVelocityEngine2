package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.client.renderer.model.Model;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimationEvaluator;
import com.terminalvelocitycabbage.engine.ecs.Component;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class AnimationControllerComponent implements Component {

    private Identifier controllerIdentifier;
    private final Map<String, AnimationState> animationStates = new HashMap<>();
    private final Set<String> activeTriggers = new HashSet<>();
    private Matrix4f[] boneMatrices; // reused by getBoneMatrices, so posing allocates nothing per frame

    @Override
    public void parseComponentField(String field, String value) {
        if (field.equals("controller")) {
            this.controllerIdentifier = Identifier.fromString(value, "animation_controller");
        }
    }

    @Override
    public void setDefaults() {
        this.controllerIdentifier = null;
        this.animationStates.clear();
        this.activeTriggers.clear();
        this.boneMatrices = null;
    }

    public Identifier getControllerIdentifier() {
        return controllerIdentifier;
    }

    public void setControllerIdentifier(Identifier controllerIdentifier) {
        this.controllerIdentifier = controllerIdentifier;
    }

    public void trigger(String triggerName) {
        activeTriggers.add(triggerName);
    }

    public Map<String, AnimationState> getAnimationStates() {
        return animationStates;
    }

    public Set<String> getActiveTriggers() {
        return activeTriggers;
    }

    // This entity's pose for model now. The array and its matrices are reused by the next call, so upload or copy them first
    public Matrix4f[] getBoneMatrices(Model model) {
        int bones = model.skeleton().bones().size();
        if (boneMatrices == null || boneMatrices.length != bones) {
            boneMatrices = new Matrix4f[bones];
            for (int i = 0; i < bones; i++) boneMatrices[i] = new Matrix4f();
        }
        return TVAnimationEvaluator.evaluate(this, model.skeleton(), boneMatrices);
    }

    public static class AnimationState {
        private float currentTime;
        private float influence;
        private float targetInfluence;
        private float lastEvaluatedTarget;
        private float startInfluence;
        private float elapsedTransitionTime;
        private float speed = 1.0f;

        public float getCurrentTime() {
            return currentTime;
        }

        public void setCurrentTime(float currentTime) {
            this.currentTime = currentTime;
        }

        public float getInfluence() {
            return influence;
        }

        public void setInfluence(float influence) {
            this.influence = influence;
        }

        public float getTargetInfluence() {
            return targetInfluence;
        }

        public void setTargetInfluence(float targetInfluence) {
            this.targetInfluence = targetInfluence;
        }

        public float getLastEvaluatedTarget() {
            return lastEvaluatedTarget;
        }

        public void setLastEvaluatedTarget(float lastEvaluatedTarget) {
            this.lastEvaluatedTarget = lastEvaluatedTarget;
        }

        public float getStartInfluence() {
            return startInfluence;
        }

        public void setStartInfluence(float startInfluence) {
            this.startInfluence = startInfluence;
        }

        public float getElapsedTransitionTime() {
            return elapsedTransitionTime;
        }

        public void setElapsedTransitionTime(float elapsedTransitionTime) {
            this.elapsedTransitionTime = elapsedTransitionTime;
        }

        public float getSpeed() {
            return speed;
        }

        public void setSpeed(float speed) {
            this.speed = speed;
        }
    }
}
