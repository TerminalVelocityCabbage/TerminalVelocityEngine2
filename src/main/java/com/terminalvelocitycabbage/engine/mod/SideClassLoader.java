package com.terminalvelocitycabbage.engine.mod;

import java.io.IOException;

/**
 * Loads its own copy of a mod's classes in some package. A client and the server it runs in the same process share the classes of
 * their mods, and with that static variables, which this keeps apart for ones that can't do without, such as compiled scripts
 */
public class SideClassLoader extends ClassLoader {

    private final String prefix;

    /**
     * @param mods the loader that has the mod, such as that of its entrypoint
     * @param packageName the package to load again, along with those inside it
     */
    public SideClassLoader(ClassLoader mods, String packageName) {
        super(mods);
        prefix = packageName + ".";
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith(prefix)) return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            var loaded = findLoadedClass(name);
            if (loaded != null) return loaded;
            try (var in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (in == null) throw new ClassNotFoundException(name);
                byte[] bytes = in.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }
}
