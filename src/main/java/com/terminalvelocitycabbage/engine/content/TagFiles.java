package com.terminalvelocitycabbage.engine.content;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.terminalvelocitycabbage.engine.content.TomlFile.Table;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import static com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory.TAG;

// Reads tags/<name>.tag.toml (docs/tags.md), the only place that says what is in a tag. All are read up front, and each kind of
// member is tagged once its registry is filled, so that a tag can hold a mod's however they were registered
public final class TagFiles {

    // One file's additions to its tag, names by key. path says whose file it is, as every mod can have one for the same tag
    private record Part(Identifier tag, String path, Table file, Map<String, List<String>> names) {}

    private final List<Part> parts = new ArrayList<>();

    // keys are those a tag file can have, such as blocks, each a list of the kind of content it is named after
    public TagFiles(GameFileSystem files, String... keys) {
        var maker = files.getFileTemplates();
        List<String> errors = new ArrayList<>();
        for (var tag : files.getResourcesOfType(TAG).keySet().stream().sorted(Comparator.comparing(Identifier::toString)).toList()) {
            files.getCopies(TAG, tag).forEach((source, resource) -> {
                var path = ContentFiles.path(TAG, tag) + (source.namespace().equals(tag.namespace()) ? "" : " of " + source.namespace());
                ContentFiles.check(path, errors, () -> {
                    var config = TomlFile.read(resource.asString());
                    if (maker != null && maker.isTemplate(config)) for (var made : maker.make(files, TAG, tag, config)) read(made.file(), path + " for " + made.of(), made.config(), keys);
                    else read(tag, path, config, keys);
                });
            });
        }
        ContentFiles.stopOn(TAG, errors);
    }

    private void read(Identifier tag, String path, CommentedConfig config, String[] keys) {
        var file = new Table(config, "above every [table]");
        Map<String, List<String>> names = new HashMap<>();
        for (var key : keys) names.put(key, file.strings(key, List.of()));
        file.finish();
        parts.add(new Part(tag, path, file, names));
    }

    // Gives tagger everything listed under key with each tag it is in, type being that of the identifiers in registry
    public <T> void apply(String key, String type, Registry<T> registry, BiConsumer<T, Identifier> tagger) {
        List<String> errors = new ArrayList<>();
        Map<Identifier, Set<T>> members = new LinkedHashMap<>();
        Map<Identifier, Set<Identifier>> included = new HashMap<>(); // the tags each lists as #namespace:name
        for (var part : parts) {
            members.putIfAbsent(part.tag, new LinkedHashSet<>());
            included.putIfAbsent(part.tag, new LinkedHashSet<>());
        }
        for (var part : parts) {
            ContentFiles.check(part.path, errors, () -> {
                for (var name : part.names.get(key)) {
                    if (!name.startsWith("#")) {
                        members.get(part.tag).addAll(part.file.matching(key, name, type, registry));
                        continue;
                    }
                    var tag = part.file.tag(key, name.substring(1));
                    if (!members.containsKey(tag)) throw part.file.error(key, "has \"" + name + "\", but there is no tag of that name."
                            + TomlFile.suggest(name, members.keySet().stream().map(known -> "#" + known.namespace() + ":" + known.name()).toList()));
                    included.get(part.tag).add(tag);
                }
            });
        }
        ContentFiles.stopOn(TAG, errors);
        // each tag once, so that ones including each other hold the same rather than never ending
        for (var tag : members.keySet()) {
            Set<Identifier> reached = new HashSet<>(Set.of(tag));
            var queue = new ArrayDeque<>(reached);
            while (!queue.isEmpty()) {
                var next = queue.remove();
                for (var member : members.get(next)) tagger.accept(member, tag);
                for (var other : included.get(next)) if (reached.add(other)) queue.add(other);
            }
        }
    }
}
