package com.terminalvelocitycabbage.engine.mod;

import com.github.zafarkhaja.semver.Version;
import com.terminalvelocitycabbage.engine.networking.Side;
import com.terminalvelocitycabbage.engine.util.touples.Pair;

import java.util.ArrayList;
import java.util.List;

public class ModInfo {

    private ModIdentity identity;
    private ModAuthors authors;
    private ModDependencies dependencies;
    private ModEntrypoints entrypoints;

    public String getNamespace() {
        return identity.namespace;
    }

    public String getName() {
        return identity.name;
    }

    public String getDescription() {
        return identity.description;
    }

    public Version getVersion() {
        //TODO replace with direct conversion to version from toml file
        return Version.parse(identity.version);
    }

    public List<String> getCreators() {
        return authors.creators;
    }

    public List<String> getContributors() {
        return authors.contributors;
    }

    /**
     * @return the name of the class this mod starts from on a side, or null if it does nothing there. Both sides may name the same one
     */
    public String getEntrypoint(Side side) {
        if (entrypoints == null) return null;
        return side == Side.CLIENT ? entrypoints.client : entrypoints.server;
    }

    public List<Pair<String, Version>> getAllDependencies() {
        List<Pair<String, Version>> deps = new ArrayList<>();
        deps.addAll(getRequiredDependencies());
        deps.addAll(getOptionalDependencies());
        return deps;
    }

    public List<Pair<String, Version>> getRequiredDependencies() {
        //TODO replace with call directly to parsed fields when issue is resolved
        List<Pair<String, Version>> requiredDeps = new ArrayList<>();
        dependencies.required.forEach(s -> {
            String[] split = s.split(":");
            requiredDeps.add(new Pair<>(split[0], Version.parse(split[1])));
        });
        return requiredDeps;
    }

    public List<Pair<String, Version>> getOptionalDependencies() {
        //TODO replace with call directly to parsed fields when issue is resolved
        List<Pair<String, Version>> optionalDeps = new ArrayList<>();
        dependencies.optional.forEach(s -> {
            String[] split = s.split(":");
            optionalDeps.add(new Pair<>(split[0], Version.parse(split[1])));
        });
        return optionalDeps;
    }

    public static class ModEntrypoints {
        String client;
        String server;
    }

    public static class ModIdentity {
        String namespace;
        String name;
        String description;
        String version; //TODO add @SpecValidator here to confirm in semver format
    }

    public static class ModAuthors {
        List<String> creators;
        List<String> contributors;
    }

    //TODO replace with converted section below pending response on https://github.com/TheElectronWill/night-config/issues/169
    public static class ModDependencies {
        List<String> required;
        List<String> optional;
    }

//    static class VersionToStringConverter implements Converter<String, Pair<String, Version>> {
//
//        @Override
//        public String convertToField(Pair<String, Version> stringVersionPair) {
//            return stringVersionPair.getValue0() + ":" + stringVersionPair.getValue1();
//        }
//
//        @Override
//        public Pair<String, Version> convertFromField(String s) {
//            String[] split = s.split(":");
//            return new Pair<>(split[0], Version.parse(split[1]));
//        }
//    }
}
