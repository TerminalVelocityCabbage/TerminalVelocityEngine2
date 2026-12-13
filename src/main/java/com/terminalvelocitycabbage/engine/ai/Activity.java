package com.terminalvelocitycabbage.engine.ai;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.registry.Identifier;

// A named group of behaviors a brain runs together. CORE always runs; of the others one runs at a time: the first, in the order
// the brain was given them, whose memory requirements hold, else IDLE
public record Activity(Identifier identifier) {

    public static final Activity CORE = new Activity(TerminalVelocityEngine.identifierOf("activity", "core"));
    public static final Activity IDLE = new Activity(TerminalVelocityEngine.identifierOf("activity", "idle"));

    public static Activity of(String namespace, String name) {
        return new Activity(new Identifier(namespace, "activity", name));
    }
}
