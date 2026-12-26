package com.terminalvelocitycabbage.engine.command;

import com.terminalvelocitycabbage.engine.registry.Registry;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * One argument of a {@link Command}: a name, how to parse the one whitespace separated token it is, the values worth
 * suggesting for it, and whether it can be left off. Build them with the factories and chain the modifiers:
 * {@code Arg.integer("time").suggests(() -> List.of("0", "1000")).optional()}
 */
public final class Arg<T> {

    private final String name;
    private final Function<String, T> parser;
    private Function<CommandContext, Collection<String>> suggestions = _ -> List.of();
    private boolean optional, greedy;
    private String description;
    private Function<CommandContext, T> fallback = _ -> null;

    private Arg(String name, Function<String, T> parser) {
        this.name = name;
        this.parser = parser;
    }

    // An argument is one token: a space always starts the next argument. The parser may throw CommandException (or anything
    // else, which reads as "invalid")
    public static <T> Arg<T> of(String name, Function<String, T> parser) {
        return new Arg<>(name, parser);
    }

    public static Arg<String> string(String name) {
        return of(name, token -> token);
    }

    public static Arg<Integer> integer(String name) {
        return of(name, Integer::parseInt);
    }

    public static Arg<Float> decimal(String name) {
        return of(name, Arg::finite);
    }

    // Java also reads NaN and Infinity as floats, and too large a number as the latter, which no command expects
    private static float finite(String token) {
        float number = Float.parseFloat(token);
        if (!Float.isFinite(number)) throw new NumberFormatException(token);
        return number;
    }

    // One of the given words, matched ignoring case, which are also its suggestions
    public static Arg<String> choice(String name, String... choices) {
        return choice(name, () -> List.of(choices));
    }

    // One of the words the supplier returns when it is typed or parsed, so the list can change (online players), which are
    // also its suggestions
    public static Arg<String> choice(String name, Supplier<Collection<String>> choices) {
        return Arg.<String>of(name, token -> choices.get().stream().filter(choice -> choice.equalsIgnoreCase(token)).findFirst()
                .orElseThrow(() -> new CommandException("Invalid " + name + ": " + token + " (one of " + String.join(", ", choices.get()) + ")")))
                .suggests(choices);
    }

    // One of a registry's contents that offered allows, typed as its identifier's name, or as namespace:name to tell apart those of
    // two mods that share a name. The registry is asked for when the command is typed, as it may fill after commands register
    public static <T> Arg<T> registered(String name, Supplier<Registry<T>> registry, Predicate<T> offered) {
        Supplier<Map<String, T>> choices = () -> {
            var all = registry.get().getRegistryContents().entrySet().stream().filter(entry -> offered.test(entry.getValue())).toList();
            Map<String, T> spelled = new TreeMap<>();
            for (var entry : all) {
                boolean shared = all.stream().filter(other -> other.getKey().name().equals(entry.getKey().name())).count() > 1;
                spelled.put(shared ? entry.getKey().namespace() + ":" + entry.getKey().name() : entry.getKey().name(), entry.getValue());
            }
            return spelled;
        };
        return Arg.<T>of(name, token -> registry.get().getRegistryContents().entrySet().stream()
                .filter(entry -> offered.test(entry.getValue()) && token.equalsIgnoreCase(entry.getKey().namespace() + ":" + entry.getKey().name())).findFirst().map(Map.Entry::getValue)
                .or(() -> choices.get().entrySet().stream().filter(choice -> choice.getKey().equalsIgnoreCase(token)).findFirst().map(Map.Entry::getValue))
                .orElseThrow(() -> new CommandException("Invalid " + name + ": " + token + " (one of " + String.join(", ", choices.get().keySet()) + ")")))
                .suggests(() -> choices.get().keySet());
    }

    public static <T> Arg<T> registered(String name, Supplier<Registry<T>> registry) {
        return registered(name, registry, _ -> true);
    }

    // Three numbers joined by commas, since a space would start the next argument: x,y,z
    public static Arg<Vector3f> vec3(String name) {
        return of(name, token -> {
            var parts = token.split(",");
            if (parts.length != 3) throw new CommandException("Invalid " + name + ": " + token + " (expected x,y,z)");
            return new Vector3f(finite(parts[0]), finite(parts[1]), finite(parts[2]));
        });
    }

    // Everything typed from here to the end of the line as one string, which must be the command's last argument
    public static Arg<String> remaining(String name) {
        var arg = new Arg<String>(name, text -> text);
        arg.greedy = true;
        return arg;
    }

    // What the argument is for, shown in the command's help
    public Arg<T> describe(String description) {
        this.description = description;
        return this;
    }

    // Values to offer while this argument is being typed; may depend on the arguments before it
    public Arg<T> suggests(Function<CommandContext, Collection<String>> suggestions) {
        this.suggestions = suggestions;
        return this;
    }

    public Arg<T> suggests(Supplier<Collection<String>> suggestions) {
        return suggests(_ -> suggestions.get());
    }

    // Can be left off the end of the command; the executor then gets null
    public Arg<T> optional() {
        optional = true;
        return this;
    }

    // Can be left off the end of the command; the executor then gets what this returns (from the arguments before it)
    public Arg<T> optional(Function<CommandContext, T> fallback) {
        this.fallback = fallback;
        return optional();
    }

    String name() {
        return name;
    }

    boolean isOptional() {
        return optional;
    }

    boolean isGreedy() {
        return greedy;
    }

    String description() {
        return description;
    }

    T fallback(CommandContext context) {
        return fallback.apply(context);
    }

    Collection<String> suggestions(CommandContext context) {
        return suggestions.apply(context);
    }

    // The tokens typed for this argument: one, or for a greedy argument everything left on the line
    T parse(List<String> given) {
        var text = String.join(" ", given);
        try {
            return parser.apply(text);
        } catch (CommandException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new CommandException("Invalid " + name + ": " + text);
        }
    }
}
