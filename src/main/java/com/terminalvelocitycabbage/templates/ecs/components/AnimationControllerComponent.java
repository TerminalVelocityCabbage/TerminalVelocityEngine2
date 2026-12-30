package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.client.renderer.model.Model;
import com.terminalvelocitycabbage.engine.client.renderer.model.Skeleton;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimation;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.TVAnimationEvaluator;
import com.terminalvelocitycabbage.engine.ecs.Component;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

public class AnimationControllerComponent implements Component {

    private Identifier controllerIdentifier;
    private final transient Map<String, AnimationState> animationStates = new HashMap<>();
    private final Set<String> activeTriggers = new HashSet<>();
    private final transient Map<Skeleton, Pose> poses = new IdentityHashMap<>(2); // reused by getBoneMatrices, so posing allocates nothing per frame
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
        this.poses.clear();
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

    public Matrix4f[] getBoneMatrices(Model model) {
        return getBoneMatrices(model.skeleton());
    }

    // This entity's pose for skeleton as of its last AnimationSystem update, posed again only after an update. The array and its
    // matrices are reused by the next call that poses, so upload or copy them first. A skeleton of only some of a model's bones,
    // with those they hang from, costs only those
    public Matrix4f[] getBoneMatrices(Skeleton skeleton) {
        var pose = poses.computeIfAbsent(skeleton, Pose::new);
        if (!pose.current) TVAnimationEvaluator.evaluate(this, skeleton, pose.matrices);
        pose.current = true;
        return pose.matrices;
    }

    private static class Pose {

        private final Matrix4f[] matrices;
        private boolean current; // since the last update

        private Pose(Skeleton skeleton) {
            matrices = new Matrix4f[skeleton.bones().size()];
            for (int i = 0; i < matrices.length; i++) matrices[i] = new Matrix4f();
        }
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
    // so an entity the system skipped (paused, or outside its view) needs no visit per frame. It is posed again at its next use
    public float takePendingTime(double clockMillis) {
        float millis = Double.isNaN(lastUpdateMillis) ? 0 : (float) (clockMillis - lastUpdateMillis);
        lastUpdateMillis = clockMillis;
        poseAgain();
        return millis;
    }

    // Has the next use evaluate the pose again, once an AnimationState was changed by hand
    public void poseAgain() {
        for (var pose : poses.values()) pose.current = false;
    }

    public static class AnimationState {
        private TVAnimation animation; // what is posed, or null for nothing; AnimationSystem sets those of its controllers
        private float currentTime;
        private float influence;
        private float targetInfluence;
        private float lastEvaluatedTarget;
        private float startInfluence;
        private float elapsedTransitionTime;
        private float speed = 1.0f;

        public TVAnimation getAnimation() {
            return animation;
        }

        public void setAnimation(TVAnimation animation) {
            this.animation = animation;
        }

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

        // Starts fading from influence to target, which AnimationSystem carries on with while its controller wants the same
        public void fade(float influence, float target) {
            this.influence = startInfluence = influence;
            targetInfluence = lastEvaluatedTarget = target;
            elapsedTransitionTime = 0;
        }

        public float getSpeed() {
            return speed;
        }

        public void setSpeed(float speed) {
            this.speed = speed;
        }
    }
}
