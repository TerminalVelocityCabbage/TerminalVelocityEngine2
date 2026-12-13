package com.terminalvelocitycabbage.engine.command;

import java.util.HashMap;
import java.util.Map;

/**
 * What an executor (or an argument's suggestions and fallback) sees of one command run: who ran it and the arguments
 * parsed so far, by name.
 */
public final class CommandContext {

    private final CommandSource source;
    private final Map<String, Object> values = new HashMap<>();

    CommandContext(CommandSource source) {
        this.source = source;
    }

    public CommandSource source() {
        return source;
    }

    // Sends feedback to whoever ran the command
    public void reply(String message) {
        source.reply(message);
    }

    // The parsed value of the named argument; null for an optional argument that wasn't given and has no fallback
    public <T> T get(String name, Class<T> type) {
        return type.cast(values.get(name));
    }

    public boolean has(String name) {
        return values.get(name) != null;
    }

    void put(String name, Object value) {
        values.put(name, value);
    }
}
