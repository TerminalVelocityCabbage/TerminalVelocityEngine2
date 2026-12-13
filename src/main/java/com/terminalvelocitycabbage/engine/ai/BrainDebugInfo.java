package com.terminalvelocitycabbage.engine.ai;

import java.io.Serializable;
import java.util.List;

// A snapshot of what a brain is doing, as text lines for a debug view (see Brain.debugInfo); serializable so a server can send it
public record BrainDebugInfo(String activity, List<String> sensors, List<String> memories, List<String> behaviors) implements Serializable {
}
