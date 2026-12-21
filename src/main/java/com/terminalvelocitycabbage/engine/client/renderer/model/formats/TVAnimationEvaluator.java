package com.terminalvelocitycabbage.engine.client.renderer.model.formats;

import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.client.renderer.model.Skeleton;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.Easing;
import com.terminalvelocitycabbage.templates.ecs.components.AnimationControllerComponent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class TVAnimationEvaluator {

    // Animation names as controllers and states hold them, parsed once: evaluation looks one up per animation per entity per frame
    private static final Map<String, Identifier> ANIMATION_IDENTIFIERS = new ConcurrentHashMap<>();

    // The registered animation named as a controller names it, or null
    public static TVAnimation animation(String name) {
        return ClientBase.getInstance().getTvAnimationRegistry().get(ANIMATION_IDENTIFIERS.computeIfAbsent(name, n -> Identifier.fromString(n, "animation")));
    }

    public static Matrix4f[] evaluate(TVAnimation animation, float time, Skeleton skeleton) {
        Matrix4f[] boneMatrices = new Matrix4f[skeleton.bones().size()];

        for (String boneName : skeleton.bones().keySet()) {
            evaluateBone(boneName, animation, time, skeleton, boneMatrices);
        }

        return boneMatrices;
    }

    private static Matrix4f evaluateBone(String boneName, TVAnimation animation, float time, Skeleton skeleton, Matrix4f[] boneMatrices) {
        int boneIndex = skeleton.boneIndices().get(boneName);
        if (boneMatrices[boneIndex] != null) return boneMatrices[boneIndex];

        Skeleton.SkeletonBone bone = skeleton.bones().get(boneName);
        Matrix4f localTransform = calculateLocalTransform(bone, new Matrix4f());

        if (animation != null) {
            float duration = animation.metadata().duration();
            float t = duration == 0 ? 0 : time % duration;
            if (t == 0 && time > 0) t = duration;
            TVAnimation.TVAnimationLayer defaultLayer = animation.layers().get("default");
            if (defaultLayer != null) {
                TVAnimation.TVAnimationKeyframe keyframes = defaultLayer.keyframes().get(boneName);
                if (keyframes != null) {
                    Vector3f animPos = evaluateTransform(keyframes.positions(), t, new Vector3f());
                    Vector3f animRot = evaluateTransform(keyframes.rotations(), t, new Vector3f());
                    Vector3f animScale = evaluateTransform(keyframes.grows(), t, new Vector3f());
                    Vector3f animOffset = evaluateTransform(keyframes.offsets(), t, new Vector3f());

                    applyAnimationToTransform(localTransform, animPos, animRot, animScale, animOffset, bone.size());
                }
            }
        }

        Matrix4f parentTransform = new Matrix4f();
        if (bone.parent().isPresent() && skeleton.bones().containsKey(bone.parent().get())) {
            parentTransform = evaluateBone(bone.parent().get(), animation, time, skeleton, boneMatrices);
        }

        Matrix4f globalTransform = new Matrix4f(parentTransform).mul(localTransform);
        boneMatrices[boneIndex] = globalTransform;
        return globalTransform;
    }

    // An animation a controller is playing, with its default layer and time looked up once per evaluation rather than per bone
    private record Playing(TVAnimation.TVAnimationLayer layer, float time, float influence) {}

    // One controller evaluation's state: the animations playing, the bones posed so far, and scratch vectors every bone reuses
    private record Pose(Skeleton skeleton, List<Playing> playing, Matrix4f[] boneMatrices, boolean[] posed,
                        Vector3f position, Vector3f rotation, Vector3f scale, Vector3f offset, Vector3f sample) {}

    // Poses skeleton for component's animation states into boneMatrices (one matrix per bone, overwritten) and returns it
    public static Matrix4f[] evaluate(AnimationControllerComponent component, Skeleton skeleton, Matrix4f[] boneMatrices) {
        var playing = new ArrayList<Playing>();
        for (var stateEntry : component.getAnimationStates().entrySet()) {
            var state = stateEntry.getValue();
            if (state.getInfluence() <= 0) continue;

            TVAnimation animation = animation(stateEntry.getKey());
            if (animation == null) continue;
            TVAnimation.TVAnimationLayer defaultLayer = animation.layers().get("default");
            if (defaultLayer == null) continue;

            float duration = animation.metadata().duration();
            float t = duration == 0 ? 0 : animation.metadata().looping() ? state.getCurrentTime() % duration : Math.min(state.getCurrentTime(), duration);
            if (animation.metadata().looping() && t == 0 && state.getCurrentTime() > 0) t = duration;
            playing.add(new Playing(defaultLayer, t, state.getInfluence()));
        }

        var pose = new Pose(skeleton, playing, boneMatrices, new boolean[boneMatrices.length],
                new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f());
        for (String boneName : skeleton.bones().keySet()) {
            evaluateBone(boneName, pose);
        }
        return boneMatrices;
    }

    // Writes the bone's model-space matrix (parent's times its own animated local one) into its slot, posing its parents first
    private static Matrix4f evaluateBone(String boneName, Pose pose) {
        int boneIndex = pose.skeleton().boneIndices().get(boneName);
        Matrix4f transform = pose.boneMatrices()[boneIndex];
        if (pose.posed()[boneIndex]) return transform;

        Skeleton.SkeletonBone bone = pose.skeleton().bones().get(boneName);
        calculateLocalTransform(bone, transform);

        // influence-weighted sum of every playing animation's keyframes for this bone
        pose.position().zero();
        pose.rotation().zero();
        pose.scale().zero();
        pose.offset().zero();
        // indexed: the recursion keeps an iterator from being optimized away, which allocated one per bone
        for (int i = 0; i < pose.playing().size(); i++) {
            var playing = pose.playing().get(i);
            TVAnimation.TVAnimationKeyframe keyframes = playing.layer().keyframes().get(boneName);
            if (keyframes == null) continue;
            pose.position().fma(playing.influence(), evaluateTransform(keyframes.positions(), playing.time(), pose.sample()));
            pose.rotation().fma(playing.influence(), evaluateTransform(keyframes.rotations(), playing.time(), pose.sample()));
            pose.scale().fma(playing.influence(), evaluateTransform(keyframes.grows(), playing.time(), pose.sample()));
            pose.offset().fma(playing.influence(), evaluateTransform(keyframes.offsets(), playing.time(), pose.sample()));
        }
        applyAnimationToTransform(transform, pose.position(), pose.rotation(), pose.scale(), pose.offset(), bone.size());

        // marked before the parent is posed, which reuses the scratch vectors but never this bone's matrix
        pose.posed()[boneIndex] = true;
        if (bone.parent().isPresent() && pose.skeleton().bones().containsKey(bone.parent().get())) {
            transform.mulLocal(evaluateBone(bone.parent().get(), pose));
        }
        return transform;
    }

    // Sets dest to the bone's rest transform relative to its parent
    private static Matrix4f calculateLocalTransform(Skeleton.SkeletonBone bone, Matrix4f dest) {
        return dest.translation(bone.position())
                .rotateZYX((float) Math.toRadians(bone.rotation().z()), (float) Math.toRadians(bone.rotation().y()), (float) Math.toRadians(bone.rotation().x()))
                .translate(bone.offset());
    }

    private static void applyAnimationToTransform(Matrix4f localTransform, Vector3f animPos, Vector3f animRot, Vector3f animScale, Vector3f animOffset, Vector3f boneSize) {
        localTransform.translate(animPos);
        localTransform.rotateZYX((float) Math.toRadians(animRot.z()), (float) Math.toRadians(animRot.y()), (float) Math.toRadians(animRot.x()));

        float sx = boneSize.x == 0 ? 1.0f + animScale.x : 1.0f + (2.0f * animScale.x / boneSize.x);
        float sy = boneSize.y == 0 ? 1.0f + animScale.y : 1.0f + (2.0f * animScale.y / boneSize.y);
        float sz = boneSize.z == 0 ? 1.0f + animScale.z : 1.0f + (2.0f * animScale.z / boneSize.z);

        localTransform.scale(sx, sy, sz);
        localTransform.translate(animOffset);
    }

    // Writes the keyframes' value at time t into dest and returns it
    private static Vector3f evaluateTransform(Map<Float, TVAnimation.TVAnimationBoneTransformation> keyframes, float t, Vector3f dest) {
        if (keyframes.isEmpty()) return dest.zero();

        Map.Entry<Float, TVAnimation.TVAnimationBoneTransformation> prev = null;
        Map.Entry<Float, TVAnimation.TVAnimationBoneTransformation> next = null;

        for (var entry : keyframes.entrySet()) {
            if (entry.getKey() <= t) {
                prev = entry;
            } else {
                next = entry;
                break;
            }
        }

        // Handle looping for catmullrom or just smooth wrap
        if (prev == null) {
            // If we are before the first keyframe, we might want to wrap to the last one if looping
            // But for now let's just use the first keyframe's value
            return dest.set(keyframes.values().iterator().next().value());
        }
        if (next == null) {
            // If we are after the last keyframe, we use the last keyframe's value
            return dest.set(prev.getValue().value());
        }

        float progress = (t - prev.getKey()) / (next.getKey() - prev.getKey());

        // Use the easing function defined at the TARGET keyframe (next)
        float e = Easing.ease(next.getValue().direction(), next.getValue().function(), progress);
        return dest.set(prev.getValue().value()).lerp(next.getValue().value(), e);
    }
}
