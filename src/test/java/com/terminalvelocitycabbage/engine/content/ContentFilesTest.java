package com.terminalvelocitycabbage.engine.content;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ContentFilesTest {

    private static final ResourceCategory KIND = new ResourceCategory("ore_deposit");

    private static Identifier id(String namespace, String name) {
        return new Identifier(namespace, "ore_deposit", name);
    }

    private static GameFileSystem files(Map<Identifier, Resource> resources) {
        var files = new GameFileSystem() {
            @Override
            public Map<Identifier, Resource> getResourcesOfType(ResourceCategory category) {
                return category == KIND ? resources : Map.of();
            }
        };
        files.setMainNamespace("game");
        return files;
    }

    @Test
    void readsTheGamesOwnFirstThenByName() {
        List<String> read = new ArrayList<>();
        ContentFiles.read(files(Map.of(id("a_mod", "coal"), new Text("tier = 1"), id("game", "tin"), new Text("tier = 2"), id("game", "iron"), new Text("tier = 3"))), KIND,
                (identifier, file) -> read.add(identifier.namespace() + ":" + identifier.name() + " " + file.getInt("tier")));
        assertEquals(List.of("game:iron 3", "game:tin 2", "a_mod:coal 1"), read);
    }

    @Test
    void namesEveryBadFileAndStillReadsTheRest() {
        List<String> read = new ArrayList<>();
        var files = files(Map.of(id("a_mod", "one"), new Text("chance = "), id("a_mod", "two"), new Text("chance = 1"), id("a_mod", "three"), new Text("chance = 2")));
        var stopped = assertThrows(RuntimeException.class, () -> ContentFiles.read(files, KIND, (identifier, file) -> {
            if (file.getInt("chance") == 2) throw new IllegalArgumentException("chance is too high");
            read.add(identifier.name());
        }));
        assertEquals(List.of("two"), read);
        var message = stopped.getMessage();
        assertTrue(message.startsWith("Bad ore deposit files:\nassets/a_mod/ore_deposits/one.ore_deposit.toml: line 1 isn't valid TOML"), message);
        assertTrue(message.contains("\nassets/a_mod/ore_deposits/three.ore_deposit.toml: chance is too high"), message);
    }

    @Test
    void readsWhatTemplatesMake() {
        var files = files(Map.of(id("game", "lode"), new Text("for = [\"tin\", \"iron\"]\ntier = 1"), id("game", "tin_lode"), new Text("tier = 2")));
        files.setFileTemplates(new FileTemplates() {
            @Override
            public boolean isTemplate(CommentedConfig file) {
                return file.contains("for");
            }

            @Override
            public List<Made> make(GameFileSystem files, ResourceCategory category, Identifier template, CommentedConfig config) {
                return config.<List<String>>get("for").stream().map(metal -> new Made(id("game", metal + "_lode"), metal, config)).toList();
            }
        });
        List<String> read = new ArrayList<>();
        ContentFiles.read(files, KIND, (identifier, file) -> read.add(identifier.name() + " " + file.getInt("tier")));
        assertEquals(List.of("iron_lode 1", "tin_lode 2"), read, "one with a file of its own isn't made");
        assertEquals("assets/game/ore_deposits/lode.ore_deposit.toml for iron", ContentFiles.path(KIND, id("game", "iron_lode")));
    }
}
