package com.terminalvelocitycabbage.engine.content;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.Collection;
import java.util.List;
import java.util.Map;

// Lets a game have one file stand for many, such as one for the logs of every wood. ContentFiles and TagFiles read what is made of it instead. Set on a file
// system with GameFileSystem.setFileTemplates
public interface FileTemplates {

    // A file made by a template, by the name it is read as. of is what it was made for, such as my_mod:ebony, which errors name
    record Made(Identifier file, String of, CommentedConfig config) {}

    boolean isTemplate(CommentedConfig file);

    // Throws an IllegalArgumentException for a mistake
    List<Made> make(GameFileSystem files, ResourceCategory category, Identifier template, CommentedConfig config);

    // Adds mistakes that only show once all templates of a category are known to errors
    default void check(GameFileSystem files, ResourceCategory category, Map<Identifier, CommentedConfig> templates, Collection<String> errors) {}
}
