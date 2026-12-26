package com.terminalvelocitycabbage.engine.command;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandDispatcherTest {

    private final CommandDispatcher dispatcher = new CommandDispatcher();
    private final List<String> replies = new ArrayList<>();
    private final List<String> ran = new ArrayList<>();

    // stands in for asking the server who is online
    private static List<String> getOnlinePlayers() {
        return List.of("alice", "bob");
    }

    @BeforeEach
    void register() {
        // /teleport <target> then either <to> or <position>, like the game's
        dispatcher.register(Command.builder("teleport").alias("tp").describe("Moves a player")
                .argument(Arg.choice("target", CommandDispatcherTest::getOnlinePlayers).describe("who to move"))
                .branch(b -> b.describe("to another player").argument(Arg.choice("to", CommandDispatcherTest::getOnlinePlayers))
                        .executor(ctx -> ran.add(ctx.get("target", String.class) + " -> " + ctx.get("to", String.class))))
                .branch(b -> b.describe("to coordinates").argument(Arg.vec3("position"))
                        .executor(ctx -> ran.add(ctx.get("target", String.class) + " -> " + ctx.get("position", Vector3f.class).z)))
                .build());
        dispatcher.register(Command.builder("time")
                .argument(Arg.choice("action", "set", "add", "remove"))
                .argument(Arg.integer("amount").describe("how much"))
                .argument(Arg.string("world").optional(_ -> "overworld"))
                .executor(ctx -> ran.add(ctx.get("action", String.class) + " " + ctx.get("amount", Integer.class) + " " + ctx.get("world", String.class)))
                .build());
    }

    @Test
    void runsByNameAliasAndOptionalFallback() {
        dispatcher.execute("/time set 5", replies::add);
        dispatcher.execute("tp alice bob", replies::add);
        dispatcher.execute("/TP bob 1,2,3", replies::add);
        dispatcher.execute("/time ADD 2 nether", replies::add);
        assertEquals(List.of("set 5 overworld", "alice -> bob", "bob -> 3.0", "add 2 nether"), ran);
        assertTrue(replies.isEmpty());
    }

    @Test
    void refusesNumbersThatArentFinite() {
        dispatcher.register(Command.builder("speed").argument(Arg.decimal("amount")).executor(ctx -> ran.add("" + ctx.get("amount", Float.class))).build());
        for (var line : List.of("speed NaN", "speed -Infinity", "speed 1e99", "tp bob 1,NaN,3")) dispatcher.execute(line, replies::add);
        dispatcher.execute("speed 1.5", replies::add);
        assertEquals(List.of("1.5"), ran);
        assertTrue(replies.contains("Invalid amount: NaN"), replies::toString);
    }

    @Test
    void tellsApartContentOfTheSameName() {
        var animals = new Registry<String>();
        dispatcher.register(Command.builder("spawn").argument(Arg.registered("animal", () -> animals, animal -> !animal.equals("rock")))
                .executor(ctx -> ran.add(ctx.get("animal", String.class))).build());
        // after the command, as content may be
        animals.register(new Identifier("game", "entity", "bear"), "a bear");
        animals.register(new Identifier("game", "entity", "deer"), "a deer");
        animals.register(new Identifier("game", "entity", "rock"), "rock");
        animals.register(new Identifier("mod", "entity", "bear"), "another bear");
        assertEquals(List.of("deer", "game:bear", "mod:bear"), dispatcher.suggest("/spawn ").stream().sorted().toList());
        for (var typed : List.of("deer", "game:deer", "game:bear", "MOD:Bear", "bear", "rock")) dispatcher.execute("/spawn " + typed, replies::add);
        assertEquals(List.of("a deer", "a deer", "a bear", "another bear"), ran);
        assertTrue(replies.contains("Invalid animal: bear (one of deer, game:bear, mod:bear)"));
    }

    @Test
    void reportsWhyNothingFit() {
        dispatcher.execute("/time set", replies::add);
        dispatcher.execute("/time set x", replies::add);
        dispatcher.execute("/nope", replies::add);
        dispatcher.execute("/tp bob 1 2 3", replies::add); // a space starts a new argument, and no shape has that many
        dispatcher.execute("/tp bob 1,2", replies::add);
        assertEquals("Missing amount", replies.get(0));
        assertTrue(replies.contains("Invalid amount: x"));
        assertTrue(replies.contains("  /time <action> <amount> [world]"));
        assertTrue(replies.contains("Unknown command: nope"));
        assertTrue(replies.contains("Too many arguments"));
        assertTrue(replies.contains("Invalid to: 1,2 (one of alice, bob)") || replies.contains("Invalid position: 1,2 (expected x,y,z)"));
        assertTrue(ran.isEmpty());
    }

    @Test
    void helpsWithWhatCanStillBeTyped() {
        assertTrue(dispatcher.help("").contains("/teleport /tp - Moves a player"));
        // each shape of a command, with its arguments' descriptions
        assertEquals(List.of("/teleport <target> <to> - to another player", "  <target> - who to move", "  <to>",
                "/teleport <target> <position> - to coordinates", "  <target> - who to move", "  <position>"), dispatcher.help("/tp"));
        // typed words narrow it to the shapes they fit, and only the arguments left are described
        assertEquals(List.of("/time set <amount> [world]", "  <amount> - how much", "  [world]"), dispatcher.help("/time set"));
        assertEquals(List.of("/teleport alice 1,2,3 - to coordinates"), dispatcher.help("/tp alice 1,2,3"));
        assertEquals(List.of("Nothing that /time takes starts with that"), dispatcher.help("/time bogus"));
        // and /help says the same through a command
        dispatcher.execute("/help time set", replies::add);
        assertEquals(dispatcher.help("time set"), replies);
    }

    @Test
    void suggestsCommandsThenArguments() {
        assertEquals("time", dispatcher.suggest("/ti").getFirst());
        assertEquals("tp", dispatcher.suggest("/tp").getFirst());
        assertEquals(List.of("set"), dispatcher.suggest("/time se"));
        assertEquals(List.of("add", "remove", "set"), dispatcher.suggest("/time ").stream().sorted().toList());
        assertEquals(List.of("alice", "bob"), dispatcher.suggest("/tp ").stream().sorted().toList());
        assertEquals(List.of("bob"), dispatcher.suggest("/tp alice b")); // from the branch taking a player, not the one taking coordinates
        assertTrue(dispatcher.suggest("/time bogus ").isEmpty());
    }
}
