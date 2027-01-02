package com.terminalvelocitycabbage.engine.client.renderer.model.formats;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.Easing;
import org.joml.Vector3f;

import java.util.*;

public record TVAnimation(
        TVAnimationMetadata metadata,
        Map<String, TVAnimationLayer> layers,
        Map<String, TVAnimationEvent> events
) {

    public static TVAnimation of(Identifier animationResource) {
        return of(ClientBase.getInstance().getFileSystem(), animationResource);
    }

    // From files, which need not be the client's
    public static TVAnimation of(GameFileSystem files, Identifier animationResource) {
        Resource resource = files.getResource(ResourceCategory.ANIMATION, animationResource);
        if (resource == null) {
            Log.crash("Could not find animation resource: " + animationResource);
            return null;
        }
        Config config = TomlFormat.instance().createParser().parse(resource.asString());
        return configOf(config);
    }

    public static TVAnimation configOf(Config config) {

        //Load metadata
        TVAnimationMetadata metadata = TVAnimationMetadata.of(config);

        //Parse layers, just the one called default without [layers]
        Map<String, TVAnimationLayer> layers = new HashMap<>();
        Config layersConfig = config.get("layers");
        if (layersConfig == null) {
            layers.put("default", TVAnimationLayer.of("default", 1, config.get("default")));
        } else {
            for (Config.Entry entry : layersConfig.entrySet()) {
                String layerName = entry.getKey();
                float influence = ((Number) entry.getValue()).floatValue();
                layers.put(layerName, TVAnimationLayer.of(layerName, influence, config.get(layerName)));
            }
        }

        // Parse events
        Map<String, TVAnimationEvent> events = new HashMap<>();
        List<Config> eventsList = config.get("event");
        if (eventsList != null) {
            for (Config eventConfig : eventsList) {
                TVAnimationEvent event = TVAnimationEvent.of(eventConfig);
                events.put(event.name(), event);
            }
        }

        return new TVAnimation(metadata, layers, events);
    }

    public record TVAnimationMetadata(
            float duration, //The length of this animation in seconds
            boolean looping
    ) {

        public static TVAnimationMetadata of(Config config) {
            if (!(config.get("duration") instanceof Number duration)) throw new IllegalArgumentException("duration is missing. It has to be how many seconds the animation takes");
            return new TVAnimationMetadata(duration.floatValue(), config.getOrElse("looping", false));
        }

    }

    public record TVAnimationLayer(
            String name,
            float influence,
            Map<String, TVAnimationKeyframe> keyframes //Bone name -> keyframes
    ) {

        public static TVAnimationLayer of(String name, float influence, Config layerConfig) {
            Map<String, TVAnimationKeyframe> keyframes = new HashMap<>();
            if (layerConfig != null) {
                for (Config.Entry boneEntry : layerConfig.entrySet()) {
                    keyframes.put(boneEntry.getKey(), TVAnimationKeyframe.of(boneEntry.getValue()));
                }
            }
            return new TVAnimationLayer(name, influence, keyframes);
        }

    }

    public record TVAnimationKeyframe(
            //A map of end time -> transformation for each transformation attribute
            Map<Float, TVAnimationBoneTransformation> positions,
            Map<Float, TVAnimationBoneTransformation> offsets,
            Map<Float, TVAnimationBoneTransformation> rotations,
            Map<Float, TVAnimationBoneTransformation> grows
    ) {

        public static TVAnimationKeyframe of(Config boneConfig) {
            Map<Float, TVAnimationBoneTransformation> positions = new TreeMap<>();
            Map<Float, TVAnimationBoneTransformation> offsets = new TreeMap<>();
            Map<Float, TVAnimationBoneTransformation> rotations = new TreeMap<>();
            Map<Float, TVAnimationBoneTransformation> grows = new TreeMap<>();

            parseTransformType(boneConfig.get("position"), positions);
            parseTransformType(boneConfig.get("offset"), offsets);
            parseTransformType(boneConfig.get("rotation"), rotations);
            parseTransformType(boneConfig.get("grow"), grows);

            return new TVAnimationKeyframe(positions, offsets, rotations, grows);
        }

        private static void parseTransformType(Config config, Map<Float, TVAnimationBoneTransformation> target) {
            if (config == null) return;
            for (Config.Entry entry : config.entrySet()) {
                float time = Float.parseFloat(entry.getKey());
                target.put(time, TVAnimationBoneTransformation.of(entry.getValue()));
            }
        }

    }

    public record TVAnimationBoneTransformation(
            Easing.Direction direction,
            Easing.Function function,
            Vector3f value
    ) {

        // [x, y, z], reached in a straight line, or { to, interpolation } for another way there
        public static TVAnimationBoneTransformation of(Object frame) {
            List<Number> to = frame instanceof Config config ? config.get("to") : (List<Number>) frame;
            List<String> interpolation = frame instanceof Config config ? config.getOrElse("interpolation", List.of("both", "linear")) : List.of("both", "linear");

            Easing.Direction direction = Easing.Direction.fromString(interpolation.get(0));
            Easing.Function function = Easing.Function.fromString(interpolation.get(1));

            Vector3f value = new Vector3f(to.get(0).floatValue(), to.get(1).floatValue(), to.get(2).floatValue());
            return new TVAnimationBoneTransformation(direction, function, value);
        }

    }

    public enum TVAnimationEventType {

        SOUND,
        GENERIC;

        public static TVAnimationEventType fromString(String type) {
            return switch(type) {
                case "sound" -> SOUND;
                case "generic" -> GENERIC;
                default -> throw new IllegalArgumentException("Invalid animation event type: " + type);
            };
        }
    }

    public record TVAnimationEvent(
            String name,
            Optional<String> layer,
            TVAnimationEventType type,
            Optional<Float> at, //The time at which this event should be published
            Optional<Float> from, //The timeframe for which this event will evaluate as "active"
            Optional<String> anchor
    ) {

        public static TVAnimationEvent of(Config eventConfig) {
            return new TVAnimationEvent(
                    eventConfig.get("name"),
                    Optional.ofNullable(eventConfig.get("layer")),
                    TVAnimationEventType.fromString(eventConfig.get("type")),
                    Optional.ofNullable(eventConfig.get("at")),
                    Optional.ofNullable(eventConfig.get("from")),
                    Optional.ofNullable(eventConfig.get("anchor"))
            );
        }

    }
}
