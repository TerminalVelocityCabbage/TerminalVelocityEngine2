package com.terminalvelocitycabbage.engine.command;

import com.terminalvelocitycabbage.engine.util.FuzzySearch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Holds the registered commands, runs a line of text as one, and suggests what to type next
 */
public class CommandDispatcher {

    // every command under each of its names and aliases, lowercase
    private final Map<String, Command> commands = new LinkedHashMap<>();

    public CommandDispatcher() {
        register(Command.builder("help").alias("?").describe("Lists the commands, or the arguments a command takes")
                .argument(Arg.remaining("command").describe("a command, and any arguments typed so far").suggests(() -> commands.keySet()).optional())
                .executor(ctx -> help(ctx.has("command") ? ctx.get("command", String.class) : "").forEach(ctx::reply))
                .build());
    }

    public void register(Command command) {
        for (var name : command.names()) {
            if (commands.putIfAbsent(name.toLowerCase(Locale.ROOT), command) != null) throw new IllegalArgumentException("A command named " + name + " is already registered");
        }
    }

    // Every registered command once, whatever it's called
    public Collection<Command> getCommands() {
        return new LinkedHashSet<>(commands.values());
    }

    // Runs the line, with or without its leading slash; whatever goes wrong is sent to the source, never thrown
    public void execute(String line, CommandSource source) {
        var tokens = words(line);
        if (tokens.isEmpty()) return;
        var command = commands.get(tokens.getFirst().toLowerCase(Locale.ROOT));
        if (command == null) {
            source.reply("Unknown command: " + tokens.getFirst());
            return;
        }
        var given = tokens.subList(1, tokens.size());
        // the first branch the tokens fit runs; when none does, the one that got furthest explains why
        String error = null;
        int furthest = -1;
        for (var branch : command.branches()) {
            var context = new CommandContext(source);
            var progress = new int[1];
            var failure = bind(branch, given, context, progress);
            if (failure == null) {
                try {
                    branch.executor().execute(context);
                } catch (CommandException e) {
                    source.reply(e.getMessage());
                }
                return;
            }
            if (progress[0] > furthest) {
                furthest = progress[0];
                error = failure;
            }
        }
        source.reply(error);
        for (var branch : command.branches()) source.reply("  " + usage(command, branch));
    }

    // What could come next at the end of the line: the registered names while typing the command, then the suggestions of the
    // argument being typed (in every branch the earlier tokens fit), each matched fuzzily against what's typed of it
    public List<String> suggest(String line) {
        var tokens = new ArrayList<>(List.of(line.stripLeading().replaceFirst("^/", "").split("\\s+", -1)));
        var partial = tokens.removeLast();
        if (tokens.isEmpty()) return FuzzySearch.rank(partial, commands.keySet());
        var command = commands.get(tokens.getFirst().toLowerCase(Locale.ROOT));
        if (command == null) return List.of();
        var typed = tokens.subList(1, tokens.size());
        var suggestions = new LinkedHashSet<String>();
        for (var branch : command.branches()) {
            var context = new CommandContext(_ -> {});
            int i = 0;
            for (var arg : branch.args()) {
                // the partial token belongs to the first argument no typed token fills
                if (arg.isGreedy() || i >= typed.size()) {
                    suggestions.addAll(FuzzySearch.rank(partial, arg.suggestions(context)));
                    break;
                }
                try {
                    context.put(arg.name(), arg.parse(typed.subList(i, i + 1)));
                } catch (CommandException e) {
                    break; // an earlier token doesn't fit this branch
                }
                i++;
            }
        }
        return List.copyOf(suggestions);
    }

    // Help for a line of whole words, with or without its leading slash: nothing typed lists the commands, and a command started
    // lists each shape of it the words fit, with what the arguments still to type are for
    public List<String> help(String line) {
        var tokens = words(line);
        if (tokens.isEmpty()) {
            return getCommands().stream().sorted(Comparator.comparing(Command::name))
                    .map(command -> "/" + String.join(" /", command.names()) + describe(command.description())).toList();
        }
        var command = commands.get(tokens.getFirst().toLowerCase(Locale.ROOT));
        if (command == null) return List.of("Unknown command: " + tokens.getFirst());
        var typed = tokens.subList(1, tokens.size());
        var lines = new ArrayList<String>();
        for (var branch : command.branches()) {
            // the arguments the typed words fill, and so can't be filled differently, then the ones left to type
            var context = new CommandContext(_ -> {});
            var left = new ArrayList<Arg<?>>();
            int i = 0;
            boolean fits = true;
            for (var arg : branch.args()) {
                // once an argument is left to type, so is every argument after it
                if (left.isEmpty() && !arg.isGreedy() && i < typed.size()) {
                    try {
                        context.put(arg.name(), arg.parse(typed.subList(i, i + 1)));
                    } catch (CommandException e) {
                        fits = false;
                        break;
                    }
                    i++;
                } else if (left.isEmpty() && arg.isGreedy() && i < typed.size()) {
                    i = typed.size();
                } else {
                    left.add(arg);
                }
            }
            if (!fits || (left.isEmpty() && i < typed.size())) continue;
            lines.add("/" + command.name() + (typed.isEmpty() ? "" : " " + String.join(" ", typed)) + usage(left) + describe(branch.description() != null ? branch.description() : command.description()));
            for (var arg : left) lines.add("  " + usage(List.of(arg)).strip() + describe(arg.description()));
        }
        return lines.isEmpty() ? List.of("Nothing that /" + command.name() + " takes starts with that") : lines;
    }

    // The words of a line without its leading slash
    private static List<String> words(String line) {
        return Arrays.stream(line.strip().replaceFirst("^/", "").split("\\s+")).filter(word -> !word.isEmpty()).toList();
    }

    private static String describe(String description) {
        return description == null ? "" : " - " + description;
    }

    // Parses the tokens into the branch's arguments in order, filling in optional ones left off; null when they all fit,
    // otherwise why they don't, with progress[0] set to how many tokens did fit
    private static String bind(Command.Branch branch, List<String> tokens, CommandContext context, int[] progress) {
        // every space starts a new argument, so more tokens than arguments can't fit (only a greedy argument takes several)
        if (tokens.size() > branch.args().size() && branch.args().stream().noneMatch(Arg::isGreedy)) return "Too many arguments";
        int i = 0;
        for (var arg : branch.args()) {
            // a greedy argument takes whatever is left, which may be nothing
            if (arg.isGreedy() && i < tokens.size()) {
                context.put(arg.name(), arg.parse(tokens.subList(i, tokens.size())));
                i = tokens.size();
                progress[0] = i;
                continue;
            }
            if (i >= tokens.size() && arg.isOptional()) {
                context.put(arg.name(), arg.fallback(context));
                continue;
            }
            if (i >= tokens.size()) return "Missing " + arg.name();
            try {
                context.put(arg.name(), arg.parse(tokens.subList(i, i + 1)));
            } catch (CommandException e) {
                return e.getMessage();
            }
            progress[0] = ++i;
        }
        return null;
    }

    // "/name <required> [optional]"
    private static String usage(Command command, Command.Branch branch) {
        return "/" + command.name() + usage(branch.args());
    }

    // " <required> [optional]" for each argument
    private static String usage(List<Arg<?>> args) {
        return args.stream().map(arg -> arg.isOptional() ? " [" + arg.name() + "]" : " <" + arg.name() + ">").collect(Collectors.joining());
    }
}
