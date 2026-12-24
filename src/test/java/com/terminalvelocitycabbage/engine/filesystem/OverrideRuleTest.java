package com.terminalvelocitycabbage.engine.filesystem;

import com.terminalvelocitycabbage.engine.filesystem.resources.OverrideRule;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.filesystem.sources.ModSource;
import com.terminalvelocitycabbage.engine.mod.Mod;
import com.terminalvelocitycabbage.engine.mod.ModEntrypoint;
import com.terminalvelocitycabbage.engine.mod.ModInfo;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.tvevents.EventBus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class OverrideRuleTest {

    private static final ResourceCategory KIND = new ResourceCategory("kind");

    @TempDir
    Path directory;

    private final List<JarFile> jars = new ArrayList<>();

    private static Identifier source(String namespace) {
        return new Identifier(namespace, "resource_source", "main");
    }

    //Registers a mod with files, by their path under assets/
    private void add(GameFileSystem files, String namespace, Map<String, String> contents) throws IOException {
        var path = directory.resolve(namespace + ".jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(path))) {
            for (var file : contents.entrySet()) {
                jar.putNextEntry(new JarEntry("assets/" + file.getKey()));
                jar.write(file.getValue().getBytes());
            }
        }
        jars.add(new JarFile(path.toFile()));
        var entrypoint = new ModEntrypoint(namespace) {
            @Override
            public void registerEventListeners(EventBus bus) {}
            @Override
            public void init() {}
            @Override
            public void destroy() {}
        };
        var info = new ModInfo() {
            @Override
            public String getNamespace() {
                return namespace;
            }
        };
        files.getSourceRegistry().register(source(namespace), new ModSource(new Mod(entrypoint, jars.getLast(), info, new EventBus(), files)));
    }

    //A mod with a file for the game, another it doesn't have, and one for a mod that isn't there, registered before the game
    private GameFileSystem files(OverrideRule rule) throws IOException {
        var files = new GameFileSystem();
        files.getResourceCategoryRegistry().register(KIND.createIdentifier("game"), KIND);
        if (rule != null) files.setOverrideRule(KIND, rule);
        add(files, "mod", Map.of("mod/kinds/a.txt", "own", "game/kinds/a.txt", "mod's", "game/kinds/b.txt", "new", "missing/kinds/a.txt", "unused"));
        add(files, "game", Map.of("game/kinds/a.txt", "game's"));
        files.init();
        assertEquals("own", files.getResource(KIND, KIND.identifierOf("mod", "a")).asString());
        assertNull(files.getResource(KIND, KIND.identifierOf("missing", "a")));
        return files;
    }

    private static List<String> copies(GameFileSystem files, String name) {
        return files.getCopies(KIND, KIND.identifierOf("game", name)).values().stream().map(Resource::asString).toList();
    }

    //Or the folder can't be deleted
    @AfterEach
    void close() throws IOException {
        for (var jar : jars) jar.close();
    }

    @Test
    void deniesUnlessAllowed() throws IOException {
        var files = files(null);
        assertEquals("game's", files.getResource(KIND, KIND.identifierOf("game", "a")).asString());
        assertEquals(List.of("game's"), copies(files, "a"));
        assertNull(files.getResource(KIND, KIND.identifierOf("game", "b")));
        assertEquals(List.of(), copies(files, "b"));
    }

    @Test
    void mergeKeepsEveryCopy() throws IOException {
        var files = files(OverrideRule.MERGE);
        assertEquals("game's", files.getResource(KIND, KIND.identifierOf("game", "a")).asString());
        assertEquals(List.of("game's", "mod's"), copies(files, "a"));
        assertEquals(List.of("new"), copies(files, "b"));
        assertEquals(List.of(source("game"), source("mod")), List.copyOf(files.getCopies(KIND, KIND.identifierOf("game", "a")).keySet()));
    }

    @Test
    void replaceTakesTheOtherSources() throws IOException {
        var files = files(OverrideRule.REPLACE);
        assertEquals("mod's", files.getResource(KIND, KIND.identifierOf("game", "a")).asString());
        assertEquals(List.of("mod's"), copies(files, "a"));
        assertEquals("new", files.getResource(KIND, KIND.identifierOf("game", "b")).asString());
    }
}
