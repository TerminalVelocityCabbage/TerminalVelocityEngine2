package com.terminalvelocitycabbage.engine.command;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A named command with aliases, arguments and an executor, built fluently:
 * <pre>
 * Command.builder("time").alias("t")
 *         .argument(Arg.choice("action", "set", "add"))
 *         .argument(Arg.integer("amount"))
 *         .executor(ctx -> ctx.reply("..."))
 *         .build();
 * </pre>
 * A command with more than one shape uses {@link Builder#branch}: each branch continues the arguments declared before
 * it with its own and has its own executor, and the first branch that fits what was typed runs.
 */
public final class Command {

    /** Runs a command once its arguments are parsed; throw {@link CommandException} to report why it can't */
    @FunctionalInterface
    public interface Executor {
        void execute(CommandContext context);
    }

    // One shape of the command: every argument in order, and what to run when they bind
    record Branch(List<Arg<?>> args, Executor executor, String description) {
    }

    private final List<String> names;
    private final List<Branch> branches;
    private final String description;

    private Command(List<String> names, List<Branch> branches, String description) {
        this.names = names;
        this.branches = branches;
        this.description = description;
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    // The name it's listed under
    public String name() {
        return names.getFirst();
    }

    // The name followed by every alias
    public List<String> names() {
        return names;
    }

    // What the command does, or null
    public String description() {
        return description;
    }

    List<Branch> branches() {
        return branches;
    }

    public static final class Builder {

        private final List<String> names = new ArrayList<>();
        private final List<Arg<?>> args = new ArrayList<>();
        private final List<Branch> branches = new ArrayList<>();
        private Executor executor;
        private String description;

        private Builder(String name) {
            names.add(name);
        }

        // What the command does, shown in its help; set inside a branch it describes just that shape
        public Builder describe(String description) {
            this.description = description;
            return this;
        }

        public Builder alias(String... aliases) {
            names.addAll(List.of(aliases));
            return this;
        }

        // Required arguments come first, then optional ones
        public Builder argument(Arg<?> arg) {
            args.add(arg);
            return this;
        }

        // What runs when the arguments declared so far are all that was typed
        public Builder executor(Executor executor) {
            this.executor = executor;
            return this;
        }

        // Another shape: the arguments declared so far, then the ones declared in body, with the executor set in body
        public Builder branch(Consumer<Builder> body) {
            var child = new Builder(names.getFirst());
            child.args.addAll(args);
            body.accept(child);
            child.addOwnBranch(); // after any branches nested in it, which are narrower shapes
            branches.addAll(child.branches);
            return this;
        }

        public Command build() {
            addOwnBranch();
            if (branches.isEmpty()) throw new IllegalStateException("Command " + names.getFirst() + " has no executor");
            return new Command(List.copyOf(names), List.copyOf(branches), description);
        }

        private void addOwnBranch() {
            if (executor == null) return;
            // an optional argument can only be followed by optional ones, or the tokens couldn't be matched to arguments
            boolean optional = false;
            for (var arg : args) {
                if (optional && !arg.isOptional()) throw new IllegalStateException("Command " + names.getFirst() + ": required argument " + arg.name() + " follows an optional one");
                optional |= arg.isOptional();
            }
            branches.add(new Branch(List.copyOf(args), executor, description));
        }
    }
}
