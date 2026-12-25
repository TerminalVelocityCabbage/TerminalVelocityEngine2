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
     * Orders mods so that each comes after those it depends on, including optional ones that are there
     * @param mods The mods to sort, by namespace
     * @return The sorted mods
     */
    private static List<Mod> sortModsByDependency(Map<String, Mod> mods) {
        Set<Mod> sorted = new LinkedHashSet<>();
        mods.values().forEach(mod -> addAfterDependencies(mod, mods, sorted, new ArrayList<>()));
        return List.copyOf(sorted);
    }

    //path holds the mods that led here, each depending on the next, so meeting one of them again means that they form a circle
    private static void addAfterDependencies(Mod mod, Map<String, Mod> mods, Set<Mod> sorted, List<String> path) {
        if (sorted.contains(mod)) return;
        String namespace = mod.getModInfo().getNamespace();
        int start = path.indexOf(namespace);
        path.add(namespace);
        if (start >= 0) {
            Log.crash("Mods depend on each other", new RuntimeException("These mods depend on each other in a circle, so none of them can load before the rest: "
                    + String.join(" -> ", path.subList(start, path.size())) + ". One of them has to stop depending on the next, in the [dependencies] of its mod-info.toml."));
        }
        for (Pair<String, Version> dependency : mod.getModInfo().getAllDependencies()) {
            //Only an optional one can be missing, the others were checked before
            if (mods.containsKey(dependency.getValue0())) addAfterDependencies(mods.get(dependency.getValue0()), mods, sorted, path);
        }
        path.removeLast();
        sorted.add(mod);
    }

    /**
     * Checks that the mods this one requires are there, and new enough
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
