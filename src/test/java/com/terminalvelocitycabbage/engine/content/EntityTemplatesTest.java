package com.terminalvelocitycabbage.engine.content;

import com.electronwill.nightconfig.core.Config;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EntityTemplatesTest {

    private static Config resolve(String file, Map<String, String> templates) {
        Map<Identifier, Resource> resources = new HashMap<>();
        templates.forEach((name, toml) -> resources.put(new Identifier("test", "entity_template", name), new Text(toml)));
        return EntityTemplates.resolve(new GameFileSystem() {
            @Override
            public Resource getResource(ResourceCategory category, Identifier identifier) {
                return resources.get(identifier);
            }

            @Override
            public Map<Identifier, Resource> getResourcesOfType(ResourceCategory category) {
                return resources;
            }
        }, new Identifier("test", "entity", "trout"), TomlFile.read(file));
    }

    @Test
    void goesOverItsParentsWithItsSettings() {
        var templates = Map.of("fish", "parent = \"test:animal\"\n[settings]\nroam = 5\n[component.swim]\nroam = \"{roam}\"\nlook = \"{mod}:{name}\"", "animal", "[component.health]\namount = 20\nheals = true");
        var trout = resolve("parent = \"test:fish\"\n[settings]\nroam = 10\n[component.health]\namount = 3", templates);
        assertEquals(10, trout.<Integer>get("component.swim.roam"));
        assertEquals("test:trout", trout.get("component.swim.look"));
        assertEquals(3, trout.<Integer>get("component.health.amount"));
        assertTrue(trout.<Boolean>get("component.health.heals"));
    }

    @Test
    void saysWhatIsWrong() {
        assertEquals("parent is \"test:fsh\", but there is no assets/test/entity_templates/fsh.entity_template.toml. Did you mean \"test:fish\"?",
                assertThrows(IllegalArgumentException.class, () -> resolve("parent = \"test:fsh\"", Map.of("fish", ""))).getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> resolve("parent = \"test:a\"", Map.of("a", "parent = \"test:a\""))).getMessage().contains("can't lead back to themselves"));
    }
}
