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
    private final transient Map<String, AnimationState> animationStates = new HashMap<>();
    private final Set<String> activeTriggers = new HashSet<>();
    private transient Matrix4f[] boneMatrices; // reused by getBoneMatrices, so posing allocates nothing per frame
    private transient Model posedModel; // the model boneMatrices were last posed for, null when they must be posed again
    // frames between AnimationSystem updates, 0 to pause (e.g. while unseen); time passes on meanwhile and is applied at the next one
    private int updateInterval = 1;
    private double lastUpdateMillis = Double.NaN; // AnimationSystem's clock at the last update, NaN before the first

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
        this.posedModel = null;
        this.updateInterval = 1;
        this.lastUpdateMillis = Double.NaN;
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

    // This entity's pose for model as of its last AnimationSystem update, posed again only after an update or for another model.
    // The array and its matrices are reused by the next call that poses, so upload or copy them first
    public Matrix4f[] getBoneMatrices(Model model) {
        if (posedModel == model) return boneMatrices;
        int bones = model.skeleton().bones().size();
        if (boneMatrices == null || boneMatrices.length != bones) {
            boneMatrices = new Matrix4f[bones];
            for (int i = 0; i < bones; i++) boneMatrices[i] = new Matrix4f();
        }
        posedModel = model;
        return TVAnimationEvaluator.evaluate(this, model.skeleton(), boneMatrices);
    }

    public int getUpdateInterval() {
        return updateInterval;
    }

    // Frames between AnimationSystem updates of this entity, 0 to pause it. Its animations keep their pace: each update advances
    // them by all the time since the last, so a game can update distant or unseen entities less often without slowing them
    public void setUpdateInterval(int updateInterval) {
        this.updateInterval = updateInterval;
    }

    // AnimationSystem: the time since the last update, which this update applies, from the system's clock (its total frame time),
    // so an entity the system skipped (paused, or outside its view) needs no visit per frame. The pose is evaluated again at its
    // next use
    public float takePendingTime(double clockMillis) {
        float millis = Double.isNaN(lastUpdateMillis) ? 0 : (float) (clockMillis - lastUpdateMillis);
        lastUpdateMillis = clockMillis;
        posedModel = null;
        return millis;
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
