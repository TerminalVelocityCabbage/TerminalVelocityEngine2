package com.terminalvelocitycabbage.engine.content;

import com.terminalvelocitycabbage.engine.registry.Identifiable;
import com.terminalvelocitycabbage.engine.registry.Identifier;

// What tag files group (TagFiles), so that other files can name all of a tag as #my_mod:logs (TomlFile.Table.named)
public interface Tagged extends Identifiable {

    boolean is(Identifier tag);
}
