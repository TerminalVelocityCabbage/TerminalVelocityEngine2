package com.terminalvelocitycabbage.templates.events;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.command.Command;
import com.terminalvelocitycabbage.engine.command.CommandDispatcher;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.registry.Identifier;

public class CommandRegistrationEvent extends Event {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "command_registration");

    private final CommandDispatcher dispatcher;

    public CommandRegistrationEvent(CommandDispatcher dispatcher) {
        super(EVENT);
        this.dispatcher = dispatcher;
    }

    public void registerCommand(Command command) {
        dispatcher.register(command);
    }
}
