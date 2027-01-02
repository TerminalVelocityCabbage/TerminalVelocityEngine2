package com.terminalvelocitycabbage.engine.client.renderer.model.formats;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.client.renderer.model.MeshTexturePair;
import com.terminalvelocitycabbage.engine.client.renderer.model.ModelConfig;
import com.terminalvelocitycabbage.engine.client.renderer.model.Skeleton;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.joml.Vector3i;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A model file: textures, variants, and cubes, most of them on bones. docs/models_and_animations.md describes the format.
 *
 * @param traits every key at the top of the file that isn't one of {@link #KEYS}, for the game to give a meaning to. Bones, cubes and faces have their own
 */
public record TVModel(
        TVModelMetadata metadata,
        Map<String, TVModelVariant> variants,
        Map<String, TVModelBone> bones,
        Map<String, Integer> boneIndices,
        Map<String, TVModelCube> cubes,
        Map<String, TVModelAnchor> anchors,
        Config traits
) {

    public static final Set<String> KEYS = Set.of("texture", "textures", "texture_size", "variants", "bone", "cube");
    public static final Set<String> BONE_KEYS = Set.of("parent", "position", "offset", "rotation", "size", "cube", "anchors");

    /** What the only texture of a model is called, and the only variant of one that lists none */
    public static final String DEFAULT = "default";

    public Skeleton getSkeleton() {
        Map<String, Skeleton.SkeletonBone> skeletonBones = new HashMap<>();
        bones.forEach((name, bone) -> skeletonBones.put(name, new Skeleton.SkeletonBone(bone.name(), bone.parent(), bone.position(), bone.offset(), bone.rotation(), bone.size())));
        Skeleton skeleton = new Skeleton(skeletonBones, boneIndices, null);
        return new Skeleton(skeletonBones, boneIndices, TVAnimationEvaluator.evaluate((TVAnimation) null, 0, skeleton));
    }

    // The bone that holds a cube, or "" without one
    public String boneOf(TVModelCube cube) {
        return cube.parent().orElse("");
    }

    // Where a cube is by the bone that holds it
    public Matrix4f place(TVModelCube cube) {
        Vector3f rotation = cube.rotation();
        return new Matrix4f().translate(cube.position()).rotateZYX((float) Math.toRadians(rotation.z), (float) Math.toRadians(rotation.y), (float) Math.toRadians(rotation.x));
    }

    // A variant that hides bones has meshes of its own; every other shares the model's mesh for the layer
    public static Identifier meshIdentifier(String namespace, TVModel model, String variantName, String layer) {
        boolean hidesBones = !model.variants().get(variantName).excludedBones().isEmpty();
        return new Identifier(namespace, "mesh", model.metadata().name() + (hidesBones ? "_" + variantName : "") + "_" + layer);
    }

    public static ModelConfig configOf(String namespace, TVModel model, String variantName) {
        TVModelVariant variant = model.variants().get(variantName);
        if (variant == null) {
            Log.error("Variant not found: " + variantName);
            return null;
        }
        List<MeshTexturePair> pairs = new ArrayList<>();
        for (String layer : model.metadata().textureLayers().keySet()) pairs.add(new MeshTexturePair(meshIdentifier(namespace, model, variantName, layer), variant.textures().get(layer)));
        return new ModelConfig(pairs, model.getSkeleton());
    }

    public static TVModel of(Identifier modelResource) {
        return of(ClientBase.getInstance().getFileSystem(), modelResource);
    }

    // From the files of either side, as a server can read a model's shape too
    public static TVModel of(GameFileSystem files, Identifier modelResource) {
        Resource resource = files.getResource(ResourceCategory.MODEL, modelResource);
        if (resource == null) {
            Log.crash("Could not find model resource: " + modelResource);
            return null;
        }
        var config = TomlFormat.newConfig(LinkedHashMap::new); // bones are numbered in the order of the file
        TomlFormat.instance().createParser().parse(resource.asString(), config, ParsingMode.REPLACE);
        return of(modelResource.name().replace('/', '_'), config);
    }

    /**
     * Reads a model file's table.
     *
     * @param name what its variants' identifiers start with
     * @throws IllegalArgumentException saying where the file is wrong, and how
     */
    public static TVModel of(String name, Config file) {
        var left = ModelCube.copy(file);
        var variants = variants(left);
        var layers = layers(left, variants);

        Map<String, TVModelBone> bones = new LinkedHashMap<>();
        Map<String, Integer> boneIndices = new HashMap<>();
        Map<String, TVModelCube> cubes = new LinkedHashMap<>();
        Map<String, TVModelAnchor> anchors = new LinkedHashMap<>();
        addCubes(left.remove("cube"), "", null, layers, cubes);
        if (table(left, "bone") instanceof Config named) for (var entry : named.entrySet()) {
            String bone = entry.getKey(), where = "bone " + bone + ": ";
            if (!(entry.getValue() instanceof Config table)) throw new IllegalArgumentException("bone " + bone + " has to be a table, [bone." + bone + "]");
            within(where, () -> {
                var own = ModelCube.copy(table);
                var drawn = addCubes(own.remove("cube"), where, bone, layers, cubes);
                if (table(own, "anchors") instanceof Config points) for (var point : points.entrySet()) anchors.put(point.getKey(), TVModelAnchor.of(point.getKey(), bone, point.getValue()));
                boneIndices.put(bone, bones.size());
                bones.put(bone, TVModelBone.of(bone, own, drawn));
            });
        }
        if (cubes.isEmpty()) throw new IllegalArgumentException("has no cube, so it draws nothing. Add one, like cube = [{ from = [0, 0, 0], to = [16, 16, 16] }]");
        for (var bone : bones.values()) {
            if (bone.parent().isPresent() && !bones.containsKey(bone.parent().get())) throw new IllegalArgumentException("bone " + bone.name() + ": parent is \"" + bone.parent().get() + "\", which isn't a bone of this model. Is it misspelled?");
        }
        for (var variant : variants.values()) for (var bone : variant.excludedBones()) {
            if (!bones.containsKey(bone)) throw new IllegalArgumentException("variant " + variant.name() + ": exclude_bones has \"" + bone + "\", which isn't a bone of this model. Is it misspelled?");
        }
        return new TVModel(new TVModelMetadata(name, layers, variants.values().iterator().next()), variants, bones, boneIndices, cubes, anchors, left);
    }

    // Each of [variants], or else one that looks as the model itself says. The first is the default
    private static Map<String, TVModelVariant> variants(Config left) {
        var own = textures(left);
        Map<String, TVModelVariant> variants = new LinkedHashMap<>();
        if (table(left, "variants") instanceof Config named) for (var name : named.valueMap().keySet()) variants.put(name, variant(name, named, own, new HashSet<>()));
        if (variants.isEmpty()) variants.put(DEFAULT, new TVModelVariant(DEFAULT, Set.of(), own));
        return variants;
    }

    // One with what it takes over from its parent, or from the model itself
    private static TVModelVariant variant(String name, Config named, Map<String, Identifier> own, Set<String> below) {
        if (!below.add(name)) throw new IllegalArgumentException("variant " + name + ": parent leads back to itself");
        Object value = named.get(List.of(name));
        if (value instanceof String texture) return new TVModelVariant(name, Set.of(), Map.of(DEFAULT, texture("variant " + name, texture)));
        if (!(value instanceof Config table)) throw ModelCube.wrong("variant " + name, "a texture or a table, like { texture = \"...\", exclude_bones = [\"...\"] }", value);
        TVModelVariant[] variant = new TVModelVariant[1];
        within("variant " + name + ": ", () -> {
            var left = ModelCube.copy(table);
            var parent = ModelCube.text(left, "parent");
            if (parent != null && !named.contains(List.of(parent))) throw new IllegalArgumentException("parent is \"" + parent + "\", which isn't a variant of this model. Is it misspelled?");
            var under = parent == null ? new TVModelVariant(name, Set.of(), own) : variant(parent, named, own, below);
            Map<String, Identifier> textures = new LinkedHashMap<>(under.textures());
            textures.putAll(textures(left));
            Set<String> excluded = new HashSet<>(under.excludedBones());
            if (left.remove("exclude_bones") instanceof Object bones) {
                if (!(bones instanceof List<?> list)) throw ModelCube.wrong("exclude_bones", "a list of bones", bones);
                for (var bone : list) excluded.add(bone.toString());
            }
            for (var key : left.valueMap().keySet()) throw new IllegalArgumentException(key + " isn't a setting of variants, which have parent, texture, textures and exclude_bones");
            variant[0] = new TVModelVariant(name, excluded, textures);
        });
        return variant[0];
    }

    // By the name cubes have for each: [textures], or the one texture there is
    private static Map<String, Identifier> textures(Config left) {
        Map<String, Identifier> textures = new LinkedHashMap<>();
        var only = ModelCube.text(left, "texture");
        if (only != null) textures.put(DEFAULT, texture("texture", only));
        if (table(left, "textures") instanceof Config named) {
            var own = ModelCube.copy(named);
            for (var name : named.valueMap().keySet()) textures.put(name, texture("textures." + name, ModelCube.text(own, name)));
        }
        return textures;
    }

    private static Identifier texture(String key, String name) {
        if (name.indexOf(':') < 1) throw new IllegalArgumentException(key + " is \"" + name + "\", but has to start with the namespace of the game or mod it is from, like \"my_game:items/bone\"");
        return Identifier.fromString(name, "texture");
    }

    // The size of each texture, all the same or each its own: texture_size = [64, 64], or { planks = [16, 16], iron = [32, 32] }. 16 by 16 unless it says
    private static Map<String, Vector2i> layers(Config left, Map<String, TVModelVariant> variants) {
        Map<String, Vector2i> layers = new LinkedHashMap<>();
        for (var variant : variants.values()) for (var name : variant.textures().keySet()) layers.put(name, new Vector2i(16));
        if (layers.isEmpty()) throw new IllegalArgumentException("texture is missing. Add the one it is drawn in, like texture = \"my_game:items/bone\", or [variants] that each have one");
        for (var variant : variants.values()) for (var name : layers.keySet()) {
            if (!variant.textures().containsKey(name)) throw new IllegalArgumentException("variant " + variant.name() + " has no texture for " + name + ", which others do. Add it to the variant or, for all of them, to the model's own [textures]");
        }
        if (left.get("texture_size") instanceof Config sizes) {
            left.remove("texture_size");
            var own = ModelCube.copy(sizes);
            for (var name : layers.keySet()) if (own.contains(List.of(name))) layers.put(name, size(own, name));
            for (var name : own.valueMap().keySet()) throw new IllegalArgumentException("texture_size has " + name + ", which isn't a texture of this model. They are " + String.join(", ", layers.keySet()));
        } else if (left.contains("texture_size")) {
            var size = size(left, "texture_size");
            layers.replaceAll((_, _) -> size);
        }
        return layers;
    }

    private static Vector2i size(Config left, String key) {
        float[] size = ModelCube.numbers(left, key, null, "[width, height]");
        return new Vector2i((int) size[0], (int) size[1]);
    }

    // Reads a list of cubes, which hang from a bone unless it is null. Gives the box around them, or null for none
    private static Vector3f[] addCubes(Object value, String where, String bone, Map<String, Vector2i> layers, Map<String, TVModelCube> cubes) {
        if (value == null) return null;
        var box = new Vector3f[] {new Vector3f(Float.POSITIVE_INFINITY), new Vector3f(Float.NEGATIVE_INFINITY)};
        int count = 0;
        for (var each : value instanceof List<?> list ? list : List.of(value)) {
            count++;
            if (!(each instanceof Config table)) throw ModelCube.wrong(where + "cube", "a list of tables, like cube = [{ from = [0, 0, 0], to = [16, 16, 16] }]", value);
            String unnamed = (bone == null ? "cube" : bone + "_cube") + (count == 1 ? "" : "_" + count);
            within((where.isEmpty() ? "" : where) + "cube number " + count + ": ", () -> {
                var cube = ModelCube.of(table);
                var name = cube.name() == null ? unnamed : cube.name();
                if (cubes.put(name, TVModelCube.of(name, bone, cube, layers.keySet())) != null) throw new IllegalArgumentException("name is \"" + name + "\", as another cube's is already");
                box[0].min(cube.from());
                box[1].max(cube.to());
            });
        }
        return box;
    }

    // Has errors say where they are, once
    private static void within(String where, Runnable reader) {
        try {
            reader.run();
        } catch (IllegalArgumentException e) {
            throw e.getMessage().startsWith("bone ") || e.getMessage().startsWith("variant ") ? e : new IllegalArgumentException(where + e.getMessage(), e);
        }
    }

    private static Config table(Config left, String key) {
        Object value = left.remove(key);
        if (value != null && !(value instanceof Config)) throw ModelCube.wrong(key, "a table", value);
        return (Config) value;
    }

    // name is that of its file, with its folders. textureLayers has the size of each texture, by name
    public record TVModelMetadata(String name, Map<String, Vector2i> textureLayers, TVModelVariant defaultVariant) {}

    // With everything it takes over from its parents. excludedBones aren't drawn, nor what hangs from them
    public record TVModelVariant(String name, Set<String> excludedBones, Map<String, Identifier> textures) {}

    public record TVModelBone(
            String name,
            Optional<String> parent,
            Vector3f position, //From its parent's
            Vector3f offset,
            Vector3f rotation,
            Vector3f size, //What animations that grow it start from
            Config traits
    ) {

        // drawn is the box around its cubes, which is its size unless it says, or null
        private static TVModelBone of(String name, Config left, Vector3f[] drawn) {
            var parent = Optional.ofNullable(ModelCube.text(left, "parent"));
            var position = vector(left, "position");
            var offset = vector(left, "offset");
            var rotation = vector(left, "rotation");
            var size = drawn == null || left.contains("size") ? vector(left, "size") : new Vector3f(drawn[1]).sub(drawn[0]);
            return new TVModelBone(name, parent, position, offset, rotation, size, left);
        }
    }

    public record TVModelCube(
            String name, //The name of this cube
            Optional<String> parent, //The bone that holds it, if any
            Vector3i size, //In pixels of its texture
            Vector3f grow,
            Vector3f position, //What it turns around, from its bone's
            Vector3f offset, //Its lowest corner, from its position
            Vector3f rotation,
            TVModelCubeTextureMapping textures,
            Config traits
    ) {

        private static TVModelCube of(String name, String bone, ModelCube cube, Set<String> layers) {
            var drawn = cube.size();
            var size = new Vector3i(ModelCube.pixels(drawn.x), ModelCube.pixels(drawn.y), ModelCube.pixels(drawn.z));
            var shrunk = new Vector3f(drawn).sub(size.x, size.y, size.z).div(2); // to what from and to say
            var position = cube.isTurned() ? cube.pivot() : new Vector3f();
            var offset = new Vector3f(cube.from()).add(shrunk).sub(position);
            if (cube.texture() == null && layers.size() > 1) throw new IllegalArgumentException("texture is missing. The model has several, so each cube has to say which of them it shows: " + String.join(", ", layers));
            var layer = cube.texture() == null ? layers.iterator().next() : cube.texture();
            if (!layers.contains(layer)) throw new IllegalArgumentException("texture is \"" + layer + "\", which isn't a texture of this model. They are " + String.join(", ", layers));
            return new TVModelCube(name, Optional.ofNullable(bone), size, new Vector3f(cube.grow()).add(shrunk), position, offset, cube.rotation(), TVModelCubeTextureMapping.of(layer, cube, size), cube.traits());
        }

    }

    public record TVModelCubeTextureMapping(
            String layer,
            Optional<TVModelFaceUV> pxFace, //Positive X Face (east)
            Optional<TVModelFaceUV> nxFace, //Negative X Face (west)
            Optional<TVModelFaceUV> pyFace, //Positive Y Face (top)
            Optional<TVModelFaceUV> nyFace, //Negative Y Face (bottom)
            Optional<TVModelFaceUV> pzFace, //Positive Z Face (south)
            Optional<TVModelFaceUV> nzFace  //Negative Z Face (north)
    ) {

        public record TVModelFaceUV(Vector2i u1v1, Vector2i u2v2, int rotation) {}

        private static TVModelCubeTextureMapping of(String layer, ModelCube cube, Vector3i size) {
            return new TVModelCubeTextureMapping(
                    layer,
                    face(cube, "east", layer, size.z, size.y),
                    face(cube, "west", layer, size.z, size.y),
                    face(cube, "top", layer, size.x, size.z),
                    face(cube, "bottom", layer, size.x, size.z),
                    face(cube, "south", layer, size.x, size.y),
                    face(cube, "north", layer, size.x, size.y)
            );
        }

        // One that doesn't say shows the texture from its top left corner
        private static Optional<TVModelFaceUV> face(ModelCube cube, String side, String layer, int width, int height) {
            var face = cube.faces().get(side);
            if (face == null) return Optional.empty();
            if (face.texture() != null && !face.texture().equals(layer)) throw new IllegalArgumentException(side + ".texture is \"" + face.texture() + "\", but every face of a model file's cube has the same. Split it into two cubes");
            for (var trait : face.traits().valueMap().keySet()) throw new IllegalArgumentException(side + "." + trait + " isn't a setting of faces in model files, which have uv and rotate");
            float[] uv = face.uv() == null ? new float[] {0, 0, width, height} : face.uv();
            return Optional.of(new TVModelFaceUV(new Vector2i(Math.round(uv[0]), Math.round(uv[1])), new Vector2i(Math.round(uv[2]), Math.round(uv[3])), face.rotate()));
        }

    }

    // A point on a bone for the game to put things at
    public record TVModelAnchor(
            String name,
            Optional<String> parent,
            Vector3f position,
            Vector3f rotation
    ) {

        // [x, y, z], or { position, rotation }
        private static TVModelAnchor of(String name, String bone, Object value) {
            var left = TomlFormat.newConfig(LinkedHashMap::new);
            if (value instanceof Config table) left.putAll(table);
            else left.set("position", value);
            return new TVModelAnchor(name, Optional.of(bone), vector(left, "position"), vector(left, "rotation"));
        }

    }

    private static Vector3f vector(Config left, String key) {
        return new Vector3f(ModelCube.numbers(left, key, new float[3], "[x, y, z]"));
    }

}
