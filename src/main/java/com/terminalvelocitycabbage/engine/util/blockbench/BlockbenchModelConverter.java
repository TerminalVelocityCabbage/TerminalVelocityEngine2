package com.terminalvelocitycabbage.engine.util.blockbench;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.json.JsonFormat;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.ModelCube;
import com.terminalvelocitycabbage.engine.filesystem.selector.FileDialogs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class BlockbenchModelConverter {

    public static void main(String[] args) {
        openAndConvert();
    }

    public static void openAndConvert() {
        Optional<Path> inputPath = FileDialogs.openFile("Select Blockbench Bedrock Geometry (.geo.json)", null, "*.geo.json");
        if (inputPath.isEmpty()) {
            System.out.println("No input file selected. Aborting.");
            return;
        }
        System.out.println("Selected input file: " + inputPath.get());

        String filename = inputPath.get().getFileName().toString();
        String modelName = filename;
        int firstDot = modelName.indexOf('.');
        if (firstDot != -1) {
            modelName = modelName.substring(0, firstDot);
        }
        
        JsonFormat jsonFormat = JsonFormat.minimalInstance();

        try (FileConfig jsonConfig = FileConfig.builder(inputPath.get(), jsonFormat).build()) {
            System.out.println("Loading config file...");
            jsonConfig.load();
            
            if (jsonConfig.isEmpty()) {
                System.out.println("Warning: Config is empty after loading. If your file is a .geo.json, try renaming it to .json so the library recognizes it, or ensure it is valid JSON.");
            }

            System.out.println("Converting to TVE Model...");
            String model = LegibleToml.write(convertJsonToTveModel(jsonConfig), 2);
            if (model.isEmpty()) {
                System.out.println("Nothing to convert. Check if the input is a valid Bedrock geometry file.");
                return;
            }

            Path defaultSavePath = inputPath.get().getParent().resolve(modelName + ".model.toml");
            Optional<Path> outputPath = FileDialogs.saveFile("Save TVE Model (.model.toml)", defaultSavePath, "*.model.toml");
            if (outputPath.isEmpty()) {
                System.out.println("No output path selected. Aborting.");
                return;
            }
            System.out.println("Selected output file: " + outputPath.get());

            Files.writeString(outputPath.get(), model);
            System.out.println("Saved TVE model to: " + outputPath.get());
        } catch (Exception e) {
            System.err.println("An error occurred during the conversion process:");
            e.printStackTrace();
        }
    }

    // A model file's table, whose texture is left to fill in. Bedrock's x axis points the other way, so its west faces are east ones here
    static Config convertJsonToTveModel(Config json) {
        Config toml = table();
        List<Config> geometries = json.get("minecraft:geometry");
        if (geometries == null || geometries.isEmpty()) return toml;
        Config geometry = geometries.getFirst(), description = geometry.get("description");
        toml.set("texture", "missing:texture");
        if (description != null && description.contains("texture_width") && description.contains("texture_height")) {
            toml.set("texture_size", List.of(description.get("texture_width"), description.get("texture_height")));
        }
        List<Config> bones = geometry.getOrElse("bones", List.of());
        Map<String, float[]> pivots = new HashMap<>();
        for (Config bone : bones) pivots.put(bone.get("name"), vector(bone, "pivot", new float[3]));
        for (Config bone : bones) toml.set(List.of("bone", bone.get("name")), convertBone(bone, pivots));
        System.out.println("Converted " + bones.size() + " bones");
        return toml;
    }

    private static Config convertBone(Config json, Map<String, float[]> pivots) {
        Config bone = table();
        String parent = json.get("parent");
        if (pivots.containsKey(parent)) bone.set("parent", parent);
        float[] pivot = pivots.get(json.<String>get("name"));
        set(bone, "position", minus(pivot, pivots.getOrDefault(parent, new float[3]))); // Bedrock has every position from the model's origin
        set(bone, "rotation", rotation(json));
        if (json.get("locators") instanceof Config locators && !locators.isEmpty()) {
            Config anchors = table();
            for (Config.Entry locator : locators.entrySet()) {
                boolean turned = locator.getValue() instanceof Config table && !isZero(rotation(table));
                Object position = list(locator.getValue() instanceof Config table ? vector(table, "offset", new float[3]) : vector(locators, locator.getKey(), new float[3]));
                if (turned) {
                    Config anchor = table();
                    anchor.set("position", position);
                    anchor.set("rotation", list(rotation(locator.getValue())));
                    position = anchor;
                }
                anchors.set(List.of(locator.getKey()), position);
            }
            bone.set("anchors", anchors);
        }
        List<Config> cubes = json.getOrElse("cubes", List.of());
        if (!cubes.isEmpty()) bone.set("cube", cubes.stream().map(cube -> convertCube(cube, pivot)).toList());
        return bone;
    }

    private static Config convertCube(Config json, float[] bonePivot) {
        Config cube = table();
        float[] from = minus(vector(json, "origin", new float[3]), bonePivot), size = vector(json, "size", new float[3]);
        cube.set("from", list(from));
        cube.set("to", list(new float[] {from[0] + size[0], from[1] + size[1], from[2] + size[2]}));
        if (json.get("inflate") instanceof Number inflate && inflate.floatValue() != 0) cube.set("grow", inflate);
        else set(cube, "grow", vector(json, "inflate", new float[3]));
        float[] rotation = rotation(json);
        set(cube, "rotation", rotation);
        if (!isZero(rotation)) cube.set("pivot", list(minus(vector(json, "pivot", bonePivot), bonePivot)));

        int x = ModelCube.pixels(size[0]), y = ModelCube.pixels(size[1]), z = ModelCube.pixels(size[2]);
        if (json.get("uv") instanceof List<?> corner) {
            // Bedrock's layout of a box, whose front is to the north and whose top is seen from behind
            int u = ((Number) corner.get(0)).intValue(), v = ((Number) corner.get(1)).intValue();
            if (y * z != 0) cube.set("east", List.of(u, v + z));
            if (y * z != 0) cube.set("west", List.of(u + z + x, v + z));
            if (x * z != 0) cube.set("top", List.of(u + z + x, v + z, u + z, v));
            if (x * z != 0) cube.set("bottom", List.of(u + z + x, v));
            if (x * y != 0) cube.set("south", List.of(u + 2 * z + x, v + z));
            if (x * y != 0) cube.set("north", List.of(u + z, v + z));
        } else if (json.get("uv") instanceof Config faces) {
            if (y * z != 0) cube.set("east", convertFace(faces.get("west"), true));
            if (y * z != 0) cube.set("west", convertFace(faces.get("east"), true));
            if (x * z != 0) cube.set("top", convertFace(faces.get("up"), false));
            if (x * z != 0) cube.set("bottom", convertFace(faces.get("down"), false));
            if (x * y != 0) cube.set("south", convertFace(faces.get("south"), true));
            if (x * y != 0) cube.set("north", convertFace(faces.get("north"), true));
        }
        return cube;
    }

    // The sides are mirrored with the x axis, the top and bottom front to back. False for a face that isn't drawn
    private static Object convertFace(Config face, boolean side) {
        List<Number> corner = face == null ? null : face.get("uv");
        if (corner == null || corner.size() < 2) return false;
        List<Number> size = face.getOrElse("uv_size", List.of());
        int u1 = corner.get(0).intValue(), v1 = corner.get(1).intValue();
        int u2 = size.size() >= 2 ? u1 + size.get(0).intValue() : corner.size() >= 4 ? corner.get(2).intValue() : u1;
        int v2 = size.size() >= 2 ? v1 + size.get(1).intValue() : corner.size() >= 4 ? corner.get(3).intValue() : v1;
        var uv = side ? List.of(u2, v1, u1, v2) : List.of(u1, v2, u2, v1);
        if (!(face.get("rotation") instanceof Number turn) || turn.intValue() == 0) return uv;
        Config turned = table();
        turned.set("uv", uv);
        turned.set("rotate", Math.floorMod(turn.intValue(), 360));
        return turned;
    }

    // Turned the other way around the axes the mirrored x axis is part of
    private static float[] rotation(Config json) {
        float[] rotation = vector(json, "rotation", new float[3]);
        return new float[] {-rotation[0], rotation[1], -rotation[2]};
    }

    private static float[] vector(Config json, String key, float[] fallback) {
        if (!(json.get(List.of(key)) instanceof List<?> list) || list.size() < 3) return fallback;
        return new float[] {((Number) list.get(0)).floatValue(), ((Number) list.get(1)).floatValue(), ((Number) list.get(2)).floatValue()};
    }

    private static float[] minus(float[] a, float[] b) {
        return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static boolean isZero(float[] vector) {
        return vector[0] == 0 && vector[1] == 0 && vector[2] == 0;
    }

    private static void set(Config table, String key, float[] vector) {
        if (!isZero(vector)) table.set(key, list(vector));
    }

    private static List<Float> list(float[] vector) {
        return List.of(vector[0], vector[1], vector[2]);
    }

    private static Config table() {
        return TomlFormat.newConfig(LinkedHashMap::new);
    }
}
