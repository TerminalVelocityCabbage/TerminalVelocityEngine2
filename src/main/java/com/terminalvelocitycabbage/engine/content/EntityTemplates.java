package com.terminalvelocitycabbage.engine.content;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory.ENTITY_TEMPLATE;

// The parents and [settings] of entity files, so that entities can share parts. A parent is an entity_templates/<name>.entity_template.toml
public final class EntityTemplates {

    private EntityTemplates() {
    }

    // A file put over its templates, with every {setting} filled in. Throws an IllegalArgumentException for a mistake
    public static CommentedConfig resolve(GameFileSystem files, Identifier file, Config config) {
        var whole = overParent(files, config, new LinkedHashSet<>());
        var settings = whole.remove("settings") instanceof Config given ? given : TomlFormat.newConfig(LinkedHashMap::new);
        Set<String> used = new HashSet<>();
        var filled = (CommentedConfig) TomlFile.fill(whole, name -> {
            used.add(name);
            if (name.equals("mod")) return file.namespace();
            if (name.equals("name")) return file.name();
            if (settings.get(List.of(name)) instanceof Object value) return value;
            throw new IllegalArgumentException("uses {" + name + "}, but there is no " + name + " under [settings]." + TomlFile.suggest(name, settings.valueMap().keySet()));
        });
        for (var setting : config.get("settings") instanceof Config own ? own.valueMap().keySet() : Set.<String>of()) { // a template's may be for what the file replaced
            if (!used.contains(setting)) throw new IllegalArgumentException("[settings] has " + setting + ", but nothing uses {" + setting + "}");
        }
        return filled;
    }

    private static CommentedConfig overParent(GameFileSystem files, Config config, Set<Identifier> parents) {
        var own = TomlFile.merge(config, TomlFormat.newConfig(LinkedHashMap::new)); // a copy, as what was read stays as it is
        var named = own.remove("parent");
        if (named == null) return own;
        var parent = Identifier.fromString(named.toString(), ENTITY_TEMPLATE.name());
        var template = files.getResource(ENTITY_TEMPLATE, parent);
        if (template == null) throw new IllegalArgumentException("parent is \"" + named + "\", but there is no " + ContentFiles.path(ENTITY_TEMPLATE, parent) + "."
                + TomlFile.suggest(named.toString(), files.getResourcesOfType(ENTITY_TEMPLATE).keySet().stream().map(each -> each.namespace() + ":" + each.name()).toList()));
        if (!parents.add(parent)) throw new IllegalArgumentException("parent is \"" + named + "\", which already has this file as a parent. Templates can't lead back to themselves");
        try {
            return TomlFile.merge(overParent(files, TomlFile.read(template.asString()), parents), own);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("its parent, " + ContentFiles.path(ENTITY_TEMPLATE, parent) + ": " + e.getMessage(), e);
        }
    }
}
