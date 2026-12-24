package com.terminalvelocitycabbage.engine.mod;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.conversion.ObjectConverter;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.github.zafarkhaja.semver.Version;
import com.terminalvelocitycabbage.engine.MainEntrypoint;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.filesystem.resources.types.JarResource;
import com.terminalvelocitycabbage.engine.networking.Side;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.engine.util.Toggle;
import com.terminalvelocitycabbage.engine.util.touples.Pair;
import com.terminalvelocitycabbage.tvevents.EventBus;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public class ModLoader {

    //Arbitrary number, not sure how many mods players will have in practice, but since the sorting algorithm used
    //for mod priority is pretty much linear this technically caps the mod count to this number in a way.
    //TODO replace this with a more clever way to detect circular dependencies larger than direct circ deps.
    public static final int MAX_SORT_ITERATIONS = 10000;

    //A mod's jar and what its mod-info.toml says
    record ModJar(JarFile file, ModInfo info) {}

    //What is in the mods folder, and the classes of all of it. Found once, so a client and the server it runs in the same process
    //load the same mods, share their classes, and one mod can use another's
    private static List<ModJar> found;
    private static ClassLoader classes;

    public static synchronized void loadAndRegisterMods(MainEntrypoint mainEntrypoint, Side side, Registry<Mod> modRegistry) {
        if (found == null) {
            found = findMods(Paths.get("mods"));
            classes = classesOf(found);
        }
        loadAndRegisterMods(found, classes, mainEntrypoint.getEventBus(), mainEntrypoint.getFileSystem(), side, modRegistry);
    }

    static List<ModJar> findMods(Path modsDir) {
        try {
            //Create the mods folder if it doesn't exist
            Files.createDirectories(modsDir);
            List<ModJar> jars = new ArrayList<>();
            try (var files = Files.list(modsDir)) {
                //If a file is not a jar mod skip it
                for (Path file : files.filter(file -> file.toString().endsWith(".jar")).sorted().toList()) {
                    JarFile jarFile = new JarFile(file.toFile());
                    //Get the information needed about this mod from it's mod-info.toml file
                    Config config = TomlFormat.instance().createParser().parse(getModInfoToml(jarFile));
                    jars.add(new ModJar(jarFile, new ObjectConverter().toObject(config, ModInfo::new)));
                }
            }
            return jars;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    //Never closed, as classes load when they are first used
    static URLClassLoader classesOf(List<ModJar> jars) {
        return new URLClassLoader(jars.stream().map(jar -> {
            try {
                return Path.of(jar.file().getName()).toUri().toURL();
            } catch (MalformedURLException e) {
                throw new UncheckedIOException(e);
            }
        }).toArray(URL[]::new), ModLoader.class.getClassLoader());
    }

    static void loadAndRegisterMods(List<ModJar> jars, ClassLoader classes, EventBus eventBus, GameFileSystem fileSystem, Side side, Registry<Mod> modRegistry) {

        //The list of mods found in this mods folder (not ordered by dependency yet)
        Map<String, Mod> unsortedMods = new HashMap<>();

        for (ModJar jar : jars) {

            //The entrypoint for this side, if this mod does anything on it
            ModEntrypoint entrypoint = createEntrypoint(jar, classes, side);
            if (entrypoint == null) continue;

            //Create a new Mod instance from this information
            Mod mod = new Mod(entrypoint, jar.file(), jar.info(), eventBus, fileSystem);
            entrypoint.mod = mod;

            //Two mods with one namespace would overwrite each other's content, and renaming either would break worlds saved with it
            Mod duplicate = unsortedMods.put(mod.getModInfo().getNamespace(), mod);
            if (duplicate != null) {
                Log.crash("Duplicate mod namespace", new RuntimeException("Two mods use the namespace '" + mod.getModInfo().getNamespace()
                        + "': " + duplicate.getJarFile().getName() + " and " + jar.file().getName() + ". Remove one of them."));
            }
        }

        // Loop through all mods and check for dependencies
        // If a dep is requested check that it has been found in the list of mod files; crash if not
        // If the dep is found check that it does not rely on the mod which depends on it; crash if yes
        // If the dep is found and there is no circ deps add it to a list of dependencies and increment it's priority by one
        // Loop through all optional dependencies and add them to the list with priority 1 also
        // Recursively loop through the list of above dependencies incrementing dependencies of dependencies until the root is found.

        //Search for missing dependencies and crash if any are missing or outdated
        Toggle allDependenciesFound = new Toggle(true);
        unsortedMods.values().forEach(mod -> {
            checkModForDependencies(mod, unsortedMods, allDependenciesFound);
        });
        if (!allDependenciesFound.getStatus()) {
            Log.crash("Mismatch or Missing Dependencies error",
                    new RuntimeException("Could not initialize all mods due to mod dependency errors. See above list of dependency errors."));
        }

        //Sort mods
        List<Mod> sortedMods = sortModsByDependency(unsortedMods);

        //Register the mods to the mod registry
        sortedMods.forEach(mod -> modRegistry.getAndRegister(new Identifier(mod.getModInfo().getNamespace(), "mod", mod.getModInfo().getNamespace()), mod));

        //Give each mod's entrypoint the mods it depends on that are there
        sortedMods.forEach(mod -> {
            Map<String, Mod> dependencies = new HashMap<>();
            for (var dependency : mod.getModInfo().getAllDependencies()) {
                if (unsortedMods.containsKey(dependency.getValue0())) dependencies.put(dependency.getValue0(), unsortedMods.get(dependency.getValue0()));
            }
            mod.getEntrypoint().dependencies = dependencies;
        });

        //Register event listeners for each mod
        sortedMods.forEach(mod -> mod.getEntrypoint().registerEventListeners(eventBus));
    }

    /**
     * Sort mods until they are in dependency order. This sort works by iterating through a copy of the unsorted list
     * and moving dependency mods to the front until all mods that other mods depend on are located before the mods
     * that depend on them.
     * @param unsortedMods The list of mods to sort through
     * @return A linked list of
     */
    private static List<Mod> sortModsByDependency(Map<String, Mod> unsortedMods) {

        LinkedList<Mod> sortedMods = new LinkedList<>(unsortedMods.values());
        List<Mod> modsToMoveToFrontOfList = new ArrayList<>();

        int numSortingIterations = 0;

        while (true) {
            if (numSortingIterations >= MAX_SORT_ITERATIONS) {
                Log.crash("Crash whilst sorting mods by dependencies",
                        new RuntimeException("Could not complete sorting mods by dependencies. This usually happens when " +
                                "there is an undetected circular dependency in your mods. For example if: " +
                                "Mod A depends on Mod B depends on Mod C depends on Mod A again. TVE does its best to " +
                                "detect circular dependencies but can only detect direct circ deps like A depends on " +
                                "B depends on A."));
            }
            modsToMoveToFrontOfList.clear();
            for (int i = 0; i < unsortedMods.size(); i++) {
                //Det all of the dependencies of this mod
                for (Pair<String, Version> stringVersionPair : sortedMods.get(i).getModInfo().getAllDependencies()) {
                    //Since some dependencies are optional we can skip it if it does not exist on the registry since
                    //Required dependencies have been validated by now
                    if (unsortedMods.containsKey(stringVersionPair.getValue0())) {
                        Mod dependency = unsortedMods.get(stringVersionPair.getValue0());
                        //If the index of the dependency is greater than the index of this mod in the sorted list
                        //That means that it would be registered too late, move it to the front of the list.
                        if (sortedMods.indexOf(dependency) > i) {
                            modsToMoveToFrontOfList.add(dependency);
                        }
                    }
                }
            }
            //If the list of mods to be moved is empty that means that we did not find any mods that are out of order
            if (modsToMoveToFrontOfList.isEmpty()) return sortedMods;
            //If we did find some mods that are too late in the list, move them to the front
            sortedMods.removeAll(modsToMoveToFrontOfList);
            modsToMoveToFrontOfList.forEach(sortedMods::addFirst);
            //Increment the number of sorting iterations in case we get to a larger than detectable circular dependency
            numSortingIterations++;
        }
    }

    /**
     * This is a recursive function that checks all dependencies of this mod and it's dependencies
     * @param mod The mod whose dependencies we are checking
     * @param foundMods The list of mods that this ModManager found in the mods folder
     * @param allDependenciesFound A toggle (true/false) that we disable if a missing or mismatch dep is found, so we can
     *                             crash after we have looked up all missing dependencies, that way the user doesn't have
     *                             to download a dep, reload the game, just to find another dep is missing. This way
     *                             they get a list of all known missing deps before a crash. Obviously if a missing dep
     *                             has a dep that is not installed we can't know about that to crash, but this is close.
     */
    private static void checkModForDependencies(Mod mod, Map<String, Mod> foundMods, Toggle allDependenciesFound) {
        //Find all <namespace:version> pars for requested dependencies from this mods dependency block
        mod.getModInfo().getRequiredDependencies().forEach(dep -> {
            //Check that the requested dependency's namespace exists on the found mods list
            if (foundMods.containsKey(dep.getValue0())) {
                //If the requested dep is found let's get the instance of that mod, so we can check the version matches too
                Mod foundDep = foundMods.get(dep.getValue0());
                //Check that the version provided is at least the version required
                if (!foundDep.getModInfo().getVersion().isHigherThanOrEquivalentTo(dep.getValue1())) {
                    //Let the user know that they have an outdated dependency
                    allDependenciesFound.disable();
                    Log.error(mod.getModInfo().getNamespace() + ":" + mod.getModInfo().getVersion() + " requires dependency: " + dep.getValue0() + ":" + dep.getValue1() + " outdated version provided: " + foundDep.getModInfo().getVersion());
                } else {
                    //Make sure that this dependency is not circular
                    foundDep.getModInfo().getAllDependencies().forEach(stringVersionPair -> {
                        if (stringVersionPair.getValue0().equals(mod.getModInfo().getNamespace())) {
                            //TODO determine if this should remain a hard crash or just be a warning to the users
                            allDependenciesFound.disable();
                            Log.error("Circular Dependency found: " + foundDep.getModInfo().getNamespace() + " and " + mod.getModInfo().getNamespace() + " depend on one another.",
                                    "This is not allowed for the sake of maintaining defined behavior. Dependencies are always registered first so that their code is executed first in the dependency tree.");
                        }
                    });
                    //If the requested dependency is found and is up-to-date and has no circular deps check its dependencies too.
                    checkModForDependencies(foundDep, foundMods, allDependenciesFound);
                }
            } else {
                //Let the user know that the dependency was not found at all in this mods folder
                allDependenciesFound.disable();
                Log.error(mod.getModInfo().getNamespace() + ":" + mod.getModInfo().getVersion() + " requires dependency: " + dep.getValue0() + ":" + dep.getValue1() + " not found");
            }
        });
    }

    /**
     * Gets the mod-info.toml data from the specified JarFile if it has one and crashes if not
     * @param jarFile the Jar file that we want the mod-info.toml file from
     * @return A string that represents the content of the mod-info.toml file
     */
    private static String getModInfoToml(JarFile jarFile) {

        Iterator<JarEntry> iterator = jarFile.entries().asIterator();

        while (iterator.hasNext()) {
            JarEntry entry = iterator.next();
            if (entry.getName().endsWith("mod-info.toml")) return new JarResource(jarFile, entry).asString();
        }

        Log.crash("Could not find mod-info.toml for mod in mods directory",
                new RuntimeException("An invalid mod was included in this mods directory."));

        return null;
    }

    //Null for a mod that is only for the other side
    private static ModEntrypoint createEntrypoint(ModJar jar, ClassLoader classes, Side side) {
        String name = jar.info().getEntrypoint(side);
        if (name == null) {
            if (jar.info().getEntrypoint(side == Side.CLIENT ? Side.SERVER : Side.CLIENT) == null) crash(jar, "names no entrypoint. Add these lines, for one or both"
                    + " sides, to its mod-info.toml:\n[entrypoints]\nclient = \"com.example.MyMod\"\nserver = \"com.example.MyMod\"", null);
            return null;
        }
        String mistake = null;
        Throwable cause = null;
        try {
            var type = Class.forName(name, true, classes);
            if (ModEntrypoint.class.isAssignableFrom(type)) return (ModEntrypoint) type.getDeclaredConstructor().newInstance();
            mistake = "names " + name + " as an entrypoint, which has to extend ModEntrypoint";
        } catch (ClassNotFoundException e) {
            mistake = "names the entrypoint " + name + ", but has no such class. Check the package and spelling in its mod-info.toml";
        } catch (NoSuchMethodException e) {
            mistake = "names the entrypoint " + name + ", which needs a constructor without parameters";
        } catch (ReflectiveOperationException | LinkageError e) {
            mistake = "couldn't start its entrypoint " + name + " on the " + side + ". Does it use classes that only the other side has?";
            cause = e;
        }
        crash(jar, mistake, cause);
        return null;
    }

    private static void crash(ModJar jar, String mistake, Throwable cause) {
        Log.crash("Can't load a mod", new RuntimeException("The mod " + Path.of(jar.file().getName()).getFileName() + " " + mistake, cause));
    }
}
