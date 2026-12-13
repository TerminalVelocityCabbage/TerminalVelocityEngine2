package com.terminalvelocitycabbage.engine.command;

/**
 * Thrown by an {@link Arg} parser or a command executor to tell the source why a command can't run. The message is
 * sent back to the source as is.
 */
public class CommandException extends RuntimeException {

    public CommandException(String message) {
        super(message);
    }
}
