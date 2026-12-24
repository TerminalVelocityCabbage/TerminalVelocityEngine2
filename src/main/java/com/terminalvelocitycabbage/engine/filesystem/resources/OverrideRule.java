package com.terminalvelocitycabbage.engine.filesystem.resources;

import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;

/**
 * What a source, such as a mod, may do with the resources of a namespace that isn't its own. Set for each
 * {@link ResourceCategory} with {@link GameFileSystem#setOverrideRule}
 */
public enum OverrideRule {
    /**
     * Nothing: its files are ignored with a warning
     */
    DENY,
    /**
     * Add to them: every source's copy of a file is kept, see {@link GameFileSystem#getCopies}
     */
    MERGE,
    /**
     * Replace them and add new ones. The last source registered wins, which for mods is one that depends on the others
     */
    REPLACE
}
