package com.terminalvelocitycabbage.engine.filesystem;

import com.terminalvelocitycabbage.engine.content.FileTemplates;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.filesystem.resources.OverrideRule;
import com.terminalvelocitycabbage.engine.filesystem.resources.Resource;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceLocation;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceSource;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.engine.registry.RegistryPair;

import java.util.*;

/**
 * A GameFileSystem is a way to merge all resources available to your project into a single virtual file system that
 * all entrypoints registered can have access to in the same unified way. The way it does this is pretty simple, but
 * not obvious without a bit of a run through.
 *
 * Firstly ClientBase and ServerBase already store a GameFileSystem so there is no need to create this yourself.
 *
 * To construct a game file system you need to define a few things for the compiler to use.
 * - ResourceSources which are basically the containers for resources, like mods, the game itself, or resourcepacks, but
 *   are not really per mod etc., it's more like per location assets exist. For example a mod may come with some default
 *   resources like configs, which would be a JarSource (which extends ResourceSource) and those configs will be likely
 *   extracted into the user's filesystem, so they can edit them, from there they would be a SystemSource, but belong to
 *   the same mod namespace.
 * - ResourceRoots which are stored on the ResourceSource that define that sub-roots for a type of resource in the
 *   source, like models, textures, etc.
 * - An OverrideRule for each category whose files other namespaces' sources may add to or replace, as none may otherwise.
 */
public class GameFileSystem {

    final Registry<ResourceSource> sourceRegistry;
    final Registry<ResourceLocation> resourceLocationRegistry;
    final Registry<ResourceCategory> resourceCategoryRegistry;
    final Map<ResourceCategory, Map<Identifier, Resource>> fileSystemContents;
    final Map<ResourceCategory, OverrideRule> overrideRules;
    final Map<Identifier, Map<Identifier, Resource>> copies; //Resources that were added to, by the source of each copy
    private FileTemplates fileTemplates; //Null for none
    private String mainNamespace; //The game's own, or null

    public GameFileSystem() {
        this.sourceRegistry = new Registry<>();
        this.resourceLocationRegistry = new Registry<>();
        this.resourceCategoryRegistry = new Registry<>();
        this.fileSystemContents = new HashMap<>();
        this.overrideRules = new HashMap<>();
        this.copies = new HashMap<>();
    }

    /**
     * Registers the provided resource to the registry of it's type
     * @param sourceIdentifier The identifier of the source this resource is retrieved from
     * @param resourceCategory The type of resource you are registering
     * @param fileName The file name that this resource can be found as
     */
    public RegistryPair<ResourceLocation> registerResource(Identifier sourceIdentifier, ResourceCategory resourceCategory, String fileName) {
        Identifier resourceIdentifier = identifierOf(sourceIdentifier.namespace(), resourceCategory, fileName);
        return resourceLocationRegistry.getAndRegister(resourceIdentifier, new ResourceLocation(sourceIdentifier, resourceCategory, resourceIdentifier, fileName));
    }

    private static Identifier identifierOf(String namespace, ResourceCategory resourceCategory, String fileName) {
        return resourceCategory.identifierOf(namespace, fileName.split("\\.")[0]);
    }

    /**
     * Sets what sources may do with a type of resource in namespaces other than their own, before this file system is
     * initialized
     * @param resourceCategory The type of resource
     * @param rule What they may do, {@link OverrideRule#DENY} unless set
     */
    public void setOverrideRule(ResourceCategory resourceCategory, OverrideRule rule) {
        overrideRules.put(resourceCategory, rule);
    }

    /**
     * Has content files that are templates read as what they make, before any are read
     */
    public void setFileTemplates(FileTemplates templates) {
        fileTemplates = templates;
    }

    /**
     * @return what makes files out of templates, or null if there are none
     */
    public FileTemplates getFileTemplates() {
        return fileTemplates;
    }

    /**
     * Sets the game's own namespace, whose content files are read before those of mods
     */
    public void setMainNamespace(String namespace) {
        mainNamespace = namespace;
    }

    public String getMainNamespace() {
        return mainNamespace;
    }

    /**
     * @return the location to register resource types
     */
    public Registry<ResourceCategory> getResourceCategoryRegistry() {
        return resourceCategoryRegistry;
    }

    /**
     * @return the location to register resource sources
     */
    public Registry<ResourceSource> getSourceRegistry() {
        return sourceRegistry;
    }

    /**
     * Initializes this file system with locations for the registered resources
     */
    public void init() {

        //Init filesystem types
        for (ResourceCategory type: resourceCategoryRegistry.getRegistryContents().values()) {
            fileSystemContents.put(type, new HashMap<>());
        }

        //Scan sources for resources
        for (Map.Entry<Identifier, ResourceSource> sourceEntry : sourceRegistry.getRegistryContents().entrySet()) {
            Identifier sourceIdentifier = sourceEntry.getKey();
            ResourceSource source = sourceEntry.getValue();
            for (ResourceCategory category : resourceCategoryRegistry.getRegistryContents().values()) {
                Collection<String> resourceNames = source.enumerateResources(category);
                for (String resourceName : resourceNames) {
                    registerResource(sourceIdentifier, category, resourceName);
                }
            }
        }

        //Compile filesystem
        for (Map.Entry<Identifier, ResourceLocation> entry : resourceLocationRegistry.getRegistryContents().entrySet()) {
            //Where the resource exists
            ResourceLocation resourceLocation = entry.getValue();
            //Get the resource from its resource location and make it available on this file system
            Resource resource = sourceRegistry.get(resourceLocation.resourceSourceIdentifier())
                    .getResource(resourceLocation.fileName(), resourceLocation.type());
            //Get the resource type and put this resource into it to be used later
            fileSystemContents.get(resourceLocation.type()).put(resourceLocation.resourceIdentifier(), resource);
        }

        //Last, so that the order sources are registered in doesn't decide who owns a resource
        sourceRegistry.getRegistryContents().forEach((sourceIdentifier, source) -> source.getForeignSources().forEach(foreign -> addForeign(sourceIdentifier, foreign)));

        listResources();
    }

    //Does with a source's resources for another namespace what the rule of each type says
    private void addForeign(Identifier sourceIdentifier, ResourceSource foreign) {
        String namespace = foreign.getNamespace();
        if (sourceRegistry.getIdentifiersWithNamespace(namespace).isEmpty()) {
            Log.info(sourceIdentifier + " has resources for " + namespace + ", which isn't installed");
            return;
        }
        for (ResourceCategory category : resourceCategoryRegistry.getRegistryContents().values()) {
            OverrideRule rule = overrideRules.getOrDefault(category, OverrideRule.DENY);
            Map<Identifier, Resource> contents = fileSystemContents.get(category);
            for (String fileName : foreign.enumerateResources(category)) {
                if (rule == OverrideRule.DENY) {
                    Log.warn(sourceIdentifier + " can't change " + category.getAssetsPath(namespace) + "/" + fileName + ", as only " + namespace + " may have " + category.name() + " files there. It is ignored");
                    continue;
                }
                Identifier identifier = identifierOf(namespace, category, fileName);
                Resource resource = foreign.getResource(fileName, category);
                if (rule == OverrideRule.REPLACE) {
                    contents.put(identifier, resource);
                    copies.put(identifier, Map.of(sourceIdentifier, resource));
                    continue;
                }
                copies.computeIfAbsent(identifier, _ -> new LinkedHashMap<>(getCopies(category, identifier))).put(sourceIdentifier, resource);
                contents.putIfAbsent(identifier, resource);
            }
        }
    }

    /**
     * Lists the resources loaded to this filesystem
     */
    public void listResources() {
        Log.info("Listing virtual filesystem resource identifiers:");
        fileSystemContents.forEach((resourceType, identifierResourceMap) -> {
            Log.info("  " + resourceType.name() + "s: (" + identifierResourceMap.size() + "):");
            identifierResourceMap.forEach((identifier, resource) -> {
                Log.info("    - " + identifier);
            });
        });
    }

    /**
     * @param resourceCategory The type of resource you are retrieving see: {@link ResourceCategory}
     * @param identifier An identifier which identifies the resource you are trying to retrieve
     *                   Ex. testmod:trex
     * @return A Resource from this file system which matches the request
     */
    public Resource getResource(ResourceCategory resourceCategory, Identifier identifier) {
        return fileSystemContents.get(resourceCategory).get(identifier);
    }

    /**
     * @param resourceCategory The type of resource you are retrieving
     * @param identifier An identifier which identifies the resource
     * @return Every copy kept of a resource by the identifier of its source, the one of the namespace's own first.
     * There is only more than one if the type's rule is {@link OverrideRule#MERGE}
     */
    public Map<Identifier, Resource> getCopies(ResourceCategory resourceCategory, Identifier identifier) {
        if (copies.containsKey(identifier)) return Collections.unmodifiableMap(copies.get(identifier));
        Resource resource = getResource(resourceCategory, identifier);
        if (resource == null) return Map.of();
        return Map.of(resourceLocationRegistry.get(identifier).resourceSourceIdentifier(), resource);
    }

    /**
     * @param resourceCategory The type of resource you are retrieving
     * @return A collection of resources with that type
     */
    public Map<Identifier, Resource> getResourcesOfType(ResourceCategory resourceCategory) {
        if (!fileSystemContents.containsKey(resourceCategory)) Log.error("No resources of type " + resourceCategory.name() + " exist on file system");
        return fileSystemContents.get(resourceCategory);
    }
}
