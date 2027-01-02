package com.terminalvelocitycabbage.templates.ai;

import com.terminalvelocitycabbage.engine.ai.Brain;
import com.terminalvelocitycabbage.engine.ai.MemoryType;
import com.terminalvelocitycabbage.engine.content.TomlFile;
import com.terminalvelocitycabbage.engine.content.TomlFile.Table;
import com.terminalvelocitycabbage.engine.ecs.Entity;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.templates.ai.behaviors.CustomBehavior;
import com.terminalvelocitycabbage.templates.ai.behaviors.FirstApplicable;
import com.terminalvelocitycabbage.templates.ecs.components.BrainComponent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BrainReaderTest {

    private static final MemoryType<Boolean> FOOD = MemoryType.of("test", "food");

    private final List<String> said = new ArrayList<>();
    private BrainReader reader;

    @BeforeEach
    void register() {
        reader = new BrainReader("test", new Registry<>(), new Registry<>(), new Registry<>(), new Registry<>());
        reader.memories().register(FOOD);
        reader.behaviors().register(new Identifier("test", "behavior_type", "say"), (line, _) -> {
            var words = line.string("words", null);
            return new CustomBehavior((_, _) -> said.add(words));
        });
        reader.behaviors().register(new Identifier("test", "behavior_type", "first"), (line, brains) -> new FirstApplicable(brains.behaviors(line, "of")));
        reader.conditions().register(new Identifier("test", "condition_type", "raining"), (when, key, _) -> {
            boolean wanted = when.flag(key, true);
            return _ -> !wanted; // it never does
        });
    }

    private Brain read(String toml) {
        return reader.read(new Table(TomlFile.read(toml), "at the top"));
    }

    private void tick(Brain brain) {
        var manager = new Manager();
        manager.registerComponent(BrainComponent.class);
        Entity entity = manager.createEntity();
        entity.addComponent(BrainComponent.class).setBrain(brain);
        brain.tick(entity);
    }

    @Test
    void runsWhatItsConditionsAllow() {
        tick(read("idle = { type = \"test:first\", of = [{ type = \"test:say\", words = \"wet\", when = { raining = true } }, { type = \"test:say\", words = \"dry\", unless = { \"test:raining\" = true } }] }"));
        assertEquals(List.of("dry"), said);
    }

    @Test
    void switchesToAnActivityWithWhatItNeeds() {
        var brain = read("idle = { type = \"test:say\", words = \"idle\" }\n[[activity]]\nname = \"test:eat\"\nneeds = \"test:food\"\nbehaviors = { type = \"test:say\", words = \"eat\" }");
        brain.setMemory(FOOD, true);
        var manager = new Manager();
        manager.registerComponent(BrainComponent.class);
        var entity = manager.createEntity();
        entity.addComponent(BrainComponent.class).setBrain(brain);
        brain.tick(entity);
        brain.tick(entity);
        assertTrue(said.contains("eat"), said::toString);
    }

    @Test
    void saysWhatIsMisspelled() {
        var unknown = assertThrows(IllegalArgumentException.class, () -> read("idle = { type = \"test:sy\" }")).getMessage();
        assertTrue(unknown.contains("there is no behavior type of that name. Did you mean \"test:say\"?"), unknown);
        var condition = assertThrows(IllegalArgumentException.class, () -> read("idle = { type = \"test:say\", words = \"a\", when = { rainin = true } }")).getMessage();
        assertTrue(condition.contains("rainin isn't a condition. Did you mean \"raining\"?"), condition);
    }
}
