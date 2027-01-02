package com.terminalvelocitycabbage.templates.events;

import com.electronwill.nightconfig.core.Config;
import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.content.EntityTemplates;
import com.terminalvelocitycabbage.engine.content.TomlFile;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.ecs.Component;
import com.terminalvelocitycabbage.engine.ecs.Manager;
import com.terminalvelocitycabbage.engine.event.Event;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.registry.Identifier;

import java.util.function.Predicate;

public class EntityTemplateRegistrationEvent extends Event {

    public static final Identifier EVENT = TerminalVelocityEngine.identifierOf("event", "EntityTemplateRegistrationEvent");

    private final Manager manager;
    private final GameFileSystem fileSystem;

    public EntityTemplateRegistrationEvent(Manager manager, GameFileSystem fileSystem) {
        super(EVENT);
        this.manager = manager;
        this.fileSystem = fileSystem;
    }

    public Identifier createEntityTemplate(String namespace, String entityName, Manager.EntityTemplateCreationCallback callback) {
        return manager.createEntityTemplate(new Identifier(namespace, "entity_template", entityName), callback).getIdentifier();
    }

    public Identifier createEntityTemplateFromFile(String namespace, String resourceName) {
        Config config = read(namespace, resourceName);
        return config == null ? null : createEntityTemplate(namespace, config.get("name"), componentsOf(config, _ -> true));
    }

    /**
     * What a template file gives its entities, for adding only some of it to entities made another way
     *
     * @param wanted which components to take, by their keys in the file
     * @return what adds them to an entity, or null if there is no such file
     */
    public Manager.EntityTemplateCreationCallback componentsFromFile(String namespace, String resourceName, Predicate<String> wanted) {
        Config config = read(namespace, resourceName);
        return config == null ? null : componentsOf(config, wanted);
    }

    private Config read(String namespace, String resourceName) {
        Identifier fileResource = entityIdentifierOf(namespace, resourceName);
        Resource resource = fileSystem.getResource(ResourceCategory.ENTITY, fileResource);
        if (resource == null) {
            Log.error("Could not find entity template file: " + fileResource);
            return null;
        }

        return EntityTemplates.resolve(fileSystem, fileResource, TomlFile.read(resource.asString()));
    }

    /**
     * The same for a template that was read already, such as one put together from several files
     *
     * @param config the template, with its components under "component"
     */
    public Manager.EntityTemplateCreationCallback componentsOf(Config config, Predicate<String> wanted) {
        return entity -> {
            Config components = config.get("component");
            if (components == null) return;

            for (Config.Entry entry : components.entrySet()) {
                if (!wanted.test(entry.getKey())) continue;
                String componentId = entry.getKey().replace("_", "");
                Object value = entry.getValue();

                Class<? extends Component> componentClass = manager.getComponentClass(componentId);
                if (componentClass == null) {
                    Log.error("Could not find component class for ID: " + componentId);
                    continue;
                }

                Component component = entity.addComponent(componentClass);
                if (value instanceof Config componentProps) {
                    for (Config.Entry propEntry : componentProps.entrySet()) {
                        Object entryValue = propEntry.getValue();
                        String stringValue = entryValue == null ? "null" : entryValue.toString();
                        component.parseComponentField(propEntry.getKey(), stringValue);
                    }
                }
            }
        };
    }

    public Identifier entityIdentifierOf(String namespace, String name) {
        return ResourceCategory.ENTITY.identifierOf(namespace, name);
    }
}
