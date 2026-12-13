package com.terminalvelocitycabbage.engine.command;

/**
 * Whoever ran a command, as far as the command needs to know: somewhere to send its feedback and errors.
 */
@FunctionalInterface
public interface CommandSource {

    void reply(String message);
}
