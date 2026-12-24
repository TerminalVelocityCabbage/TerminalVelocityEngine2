package com.terminalvelocitycabbage.engine.mod;

import com.terminalvelocitycabbage.engine.Entrypoint;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.tvevents.EventBus;

import java.util.Map;

public abstract class ModEntrypoint extends Entrypoint {

    //Set by ModLoader
    Mod mod;
    Map<String, Mod> dependencies;

    public ModEntrypoint(String namespace) {
        super(namespace);
    }

    public Mod getMod() {
        return mod;
    }

    public Map<String, Mod> getDependencies() {
        return dependencies;
    }

    protected EventBus getEventBus() {
        return mod.getEventBus();
    }

    //The files of the side this runs on: the game's and every mod's
    protected GameFileSystem getFileSystem() {
        return mod.getFileSystem();
    }
}
