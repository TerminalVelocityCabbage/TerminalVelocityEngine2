package com.terminalvelocitycabbage.engine.mod;

import com.terminalvelocitycabbage.engine.filesystem.GameFileSystem;
import com.terminalvelocitycabbage.engine.networking.Side;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.tvevents.EventBus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;

import static org.junit.jupiter.api.Assertions.*;

class ModLoaderTest {

    @TempDir
    Path directory;

    private List<ModLoader.ModJar> found;
    private URLClassLoader classes;

    private void jar(String namespace, String dependencies, String entrypoints) throws IOException {
        jar(namespace, dependencies, "", entrypoints);
    }

    //Compiles a mod of one class, whose constructor counts how often it ran, to a jar
    private void jar(String namespace, String dependencies, String optionalDependencies, String entrypoints) throws IOException {
        var folder = Files.createDirectories(directory.resolve(namespace));
        var source = folder.resolve("Entry.java");
        Files.writeString(source, """
                package %1$s;
                public class Entry extends com.terminalvelocitycabbage.engine.mod.ModEntrypoint {
                    public static int made;
                    public Entry() { super("%1$s"); made++; }
                    public void registerEventListeners(com.terminalvelocitycabbage.tvevents.EventBus bus) {}
                    public void init() {}
                    public void destroy() {}
                }
                """.formatted(namespace));
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", folder.toString(), "-cp", System.getProperty("java.class.path"), source.toString()));
        try (var jar = new JarOutputStream(Files.newOutputStream(Files.createDirectories(directory.resolve("mods")).resolve(namespace + ".jar")))) {
            jar.putNextEntry(new JarEntry("mod-info.toml"));
            jar.write("""
                    [identity]
                    namespace = "%s"
                    name = "Test"
                    description = ""
                    version = "1.0.0"
                    [authors]
                    creators = []
                    contributors = []
                    [dependencies]
                    required = [%s]
                    optional = [%s]
                    %s
                    """.formatted(namespace, dependencies, optionalDependencies, entrypoints).getBytes());
            jar.putNextEntry(new JarEntry(namespace + "/Entry.class"));
            jar.write(Files.readAllBytes(folder.resolve(namespace).resolve("Entry.class")));
        }
    }

    //As a game does when it starts
    private void find() {
        found = ModLoader.findMods(directory.resolve("mods"));
        classes = ModLoader.classesOf(found);
    }

    //Which a game never does, but the folder can't be deleted before
    @AfterEach
    void close() throws IOException {
        classes.close();
        for (var jar : found) jar.file().close();
    }

    private Registry<Mod> load(Side side) {
        var registry = new Registry<Mod>();
        ModLoader.loadAndRegisterMods(found, classes, new EventBus(), new GameFileSystem(), side, registry);
        return registry;
    }

    private void server(String namespace, String dependencies, String optionalDependencies) throws IOException {
        jar(namespace, dependencies, optionalDependencies, "[entrypoints]\nserver = \"" + namespace + ".Entry\"");
    }

    //What the loader says is wrong with the mods
    private String mistake() {
        find();
        return assertThrows(RuntimeException.class, () -> load(Side.SERVER)).getCause().getMessage();
    }

    @Test
    void loadsDependenciesFirst() throws IOException {
        server("a", "\"b:1.0.0\"", "\"missing:1.0.0\"");
        server("b", "\"d:1.0.0\"", "\"c:1.0.0\"");
        server("c", "\"d:0.9.0\"", "");
        server("d", "", "");
        find();
        assertEquals(List.of("d", "c", "b", "a"), load(Side.SERVER).getRegistryContents().values().stream().map(mod -> mod.getModInfo().getNamespace()).toList());
    }

    @Test
    void namesModsThatDependOnEachOther() throws IOException {
        server("a", "\"b:1.0.0\"", "");
        server("b", "\"c:1.0.0\"", "");
        server("c", "\"a:1.0.0\"", "");
        server("outside", "\"a:1.0.0\"", "");
        var mistake = mistake();
        for (var link : List.of("a -> b", "b -> c", "c -> a")) assertTrue(mistake.contains(link), mistake);
        assertFalse(mistake.contains("outside"), mistake);
    }

    //however it closes the circle, neither can go first
    @Test
    void optionalDependenciesCannotCloseACircle() throws IOException {
        server("a", "", "\"b:1.0.0\"");
        server("b", "", "\"a:1.0.0\"");
        assertTrue(mistake().contains("a -> b"));
    }

    @Test
    void refusesMissingAndOutdatedDependencies() throws IOException {
        server("a", "\"missing:1.0.0\"", "");
        assertTrue(mistake().contains("dependency errors"));
        close();
        server("a", "\"b:1.0.1\"", "");
        server("b", "", "");
        assertTrue(mistake().contains("dependency errors"));
    }

    @Test
    void refusesTwoModsWithOneNamespace() throws IOException {
        server("a", "", "");
        Files.copy(directory.resolve("mods/a.jar"), directory.resolve("mods/again.jar"));
        var mistake = mistake();
        assertTrue(mistake.contains("a.jar") && mistake.contains("again.jar"), mistake);
    }

    @Test
    void sharesClassesBetweenSides() throws Exception {
        jar("a", "\"b:1.0.0\"", "[entrypoints]\nserver = \"a.Entry\"");
        jar("b", "", "[entrypoints]\nclient = \"b.Entry\"\nserver = \"b.Entry\"");
        find();
        var client = load(Side.CLIENT).getRegistryContents().values();
        assertEquals(1, client.size()); //a is only for servers
        var server = load(Side.SERVER).getRegistryContents().values().stream().toList();
        assertEquals("b", server.getFirst().getModInfo().getNamespace()); //what a depends on comes first
        assertSame(server.getFirst(), server.getLast().getEntrypoint().getDependencies().get("b"));
        assertSame(server.getLast(), server.getLast().getEntrypoint().getMod());
        assertEquals(2, classes.loadClass("b.Entry").getField("made").get(null));
        //except those that ask for their own
        var own = new SideClassLoader(classes, "b").loadClass("b.Entry");
        assertNotSame(classes.loadClass("b.Entry"), own);
        assertEquals(0, own.getField("made").get(null));
    }

    @Test
    void saysWhatIsWrongWithAnEntrypoint() throws IOException {
        jar("a", "", "[entrypoints]\nclient = \"a.Missing\"");
        find();
        assertTrue(assertThrows(RuntimeException.class, () -> load(Side.CLIENT)).getCause().getMessage().contains("a.jar names the entrypoint a.Missing, but has no such class"));
        close();
        jar("a", "", "");
        find();
        assertTrue(assertThrows(RuntimeException.class, () -> load(Side.CLIENT)).getCause().getMessage().contains("names no entrypoint"));
    }
}
