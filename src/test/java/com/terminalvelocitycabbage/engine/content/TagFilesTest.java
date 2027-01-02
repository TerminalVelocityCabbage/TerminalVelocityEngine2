package com.terminalvelocitycabbage.engine.content;

import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TagFilesTest {

    private record Block(Identifier getIdentifier, Set<Identifier> tags) implements Tagged {

        @Override
        public boolean is(Identifier tag) {
            return tags.contains(tag);
        }
    }

    private static Identifier tag(String name) {
        return new Identifier("test", "tag", name);
    }

    // Tags blocks oak and pine with files given by tag name, or by <mod>/<tag name> for those a mod adds
    private static Registry<Block> tagged(Map<String, String> files) {
        Map<Identifier, Resource> resources = new HashMap<>();
        Map<Identifier, Map<Identifier, Resource>> copies = new HashMap<>();
        files.forEach((path, toml) -> {
            var tag = tag(path.substring(path.indexOf('/') + 1));
            var source = path.contains("/") ? path.substring(0, path.indexOf('/')) : "test";
            resources.put(tag, new Text(toml));
            copies.computeIfAbsent(tag, _ -> new HashMap<>()).put(new Identifier(source, "resource_source", "main"), new Text(toml));
        });
        var blocks = new Registry<Block>();
        for (var name : new String[]{"oak", "pine"}) blocks.register(new Block(new Identifier("test", "block", name), new HashSet<>()));
        new TagFiles(new GameFileSystem() {
            @Override
            public Map<Identifier, Resource> getResourcesOfType(ResourceCategory category) {
                return resources;
            }

            @Override
            public Map<Identifier, Resource> getCopies(ResourceCategory category, Identifier identifier) {
                return copies.get(identifier);
            }
        }, "blocks").apply("blocks", "block", blocks, (block, tag) -> block.tags().add(tag));
        return blocks;
    }

    private static boolean is(Registry<Block> blocks, String block, String tag) {
        return blocks.get(new Identifier("test", "block", block)).is(tag(tag));
    }

    @Test
    void tagsIncludeOtherTags() {
        var blocks = tagged(Map.of("logs", "blocks = [\"#test:hard\", \"test:pine\"]", "hard", "blocks = \"test:oak\""));
        assertTrue(is(blocks, "oak", "logs") && is(blocks, "pine", "logs") && is(blocks, "oak", "hard"));
        assertFalse(is(blocks, "pine", "hard"));
    }

    @Test
    void tagsIncludingEachOtherHoldTheSame() {
        var blocks = tagged(Map.of("a", "blocks = [\"#test:b\", \"test:oak\"]", "b", "blocks = [\"#test:a\", \"test:pine\"]"));
        for (var tag : new String[]{"a", "b"}) assertTrue(is(blocks, "oak", tag) && is(blocks, "pine", tag));
    }

    @Test
    void joinsEveryFileOfATag() {
        var blocks = tagged(Map.of("logs", "blocks = \"test:oak\"", "a_mod/logs", "blocks = \"test:pine\""));
        assertTrue(is(blocks, "oak", "logs") && is(blocks, "pine", "logs"));
        var message = assertThrows(RuntimeException.class, () -> tagged(Map.of("logs", "blocks = \"test:oak\"", "a_mod/logs", "block = \"test:pine\""))).getMessage();
        assertTrue(message.contains("assets/test/tags/logs.tag.toml of a_mod: block isn't a known setting. Did you mean \"blocks\"?"), message);
    }

    @Test
    void namesMistakes() {
        var message = assertThrows(RuntimeException.class, () -> tagged(Map.of("a", "blocks = \"test:oat\"", "logs", "blocks = \"#test:log\""))).getMessage();
        assertTrue(message.contains("assets/test/tags/a.tag.toml: blocks is \"test:oat\", but there is no block of that name. Did you mean \"test:oak\"?"), message);
        assertTrue(message.contains("assets/test/tags/logs.tag.toml: blocks has \"#test:log\", but there is no tag of that name. Did you mean \"#test:logs\"?"), message);
    }
}
