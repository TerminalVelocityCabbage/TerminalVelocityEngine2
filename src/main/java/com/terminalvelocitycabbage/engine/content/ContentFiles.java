package com.terminalvelocitycabbage.engine.content;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

// Reads the TOML files content is made from, of any namespace. Mods can read kinds of their own with it. A mistake in one file
// doesn't hide those in the others: all are read, then the game stops, naming every bad one
public final class ContentFiles {

    private ContentFiles() {
    }

    // What the files templates make are called in errors, as there are no files of those names
    private static final Map<Identifier, String> ORIGINS = new ConcurrentHashMap<>();

    // Gives reader the identifier and contents of every file of a category. It throws an IllegalArgumentException for a mistake
    public static void read(GameFileSystem files, ResourceCategory category, BiConsumer<Identifier, CommentedConfig> reader) {
        List<String> errors = new ArrayList<>();
        read(files, category, errors, reader);
        stopOn(category, errors);
    }

    // The same, but adds mistakes to errors, to stop on once more is checked. In the same order every run, as content is registered
    // in it, and the game's own (GameFileSystem.setMainNamespace) first, so that mods replace what is in it. A template is given as
    // each file it makes (FileTemplates)
    public static void read(GameFileSystem files, ResourceCategory category, Collection<String> errors, BiConsumer<Identifier, CommentedConfig> reader) {
        var maker = files.getFileTemplates();
        var order = Comparator.comparing((Identifier file) -> !file.namespace().equals(files.getMainNamespace())).thenComparing(Identifier::toString);
        Map<Identifier, CommentedConfig> read = new TreeMap<>(order), templates = new TreeMap<>(order);
        files.getResourcesOfType(category).forEach((file, resource) -> check(category, file, errors, () -> {
            var config = TomlFile.read(resource.asString());
            (maker != null && maker.isTemplate(config) ? templates : read).put(file, config);
        }));
        var written = Set.copyOf(read.keySet()); // one of its own name is used instead of the one a template would make
        templates.forEach((template, config) -> check(category, template, errors, () -> maker.make(files, category, template, config).forEach(made -> {
            var file = made.file();
            if (written.contains(file)) return;
            if (read.put(file, made.config()) != null) throw new IllegalArgumentException("makes " + file.namespace() + ":" + file.name() + ", as another template does");
            ORIGINS.put(file, path(category, template) + " for " + made.of());
        })));
        if (maker != null) maker.check(files, category, templates, errors);
        read.forEach((file, config) -> check(category, file, errors, () -> reader.accept(file, config)));
    }

    // Does part of reading a file, adding a mistake it throws to errors
    public static void check(ResourceCategory category, Identifier file, Collection<String> errors, Runnable part) {
        check(path(category, file), errors, part);
    }

    // The same for a file called something else, as one of several copies is
    public static void check(String path, Collection<String> errors, Runnable part) {
        try {
            part.run();
        } catch (IllegalArgumentException e) {
            errors.add(path + ": " + e.getMessage());
        }
    }

    // Playing on without what is in a bad file would change worlds
    public static void stopOn(ResourceCategory category, Collection<String> errors) {
        if (!errors.isEmpty()) Log.crash("Bad " + category.name().replace('_', ' ') + " files:\n" + String.join("\n", errors));
    }

    public static String path(ResourceCategory category, Identifier file) {
        var origin = ORIGINS.get(category.identifierOf(file.namespace(), file.name()));
        return origin != null ? origin : category.getAssetsPath(file.namespace()) + "/" + file.name() + "." + category.name() + ".toml";
    }
}
