package com.terminalvelocitycabbage.engine.content;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.io.IndentStyle;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.terminalvelocitycabbage.engine.client.renderer.model.formats.ModelCube;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// Reading content files so that new modders can fix their mistakes: every error says where it is,
// what was written and what can be there instead, and anything nothing reads is an error, so typos don't pass silently
public final class TomlFile {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    private TomlFile() {
    }

    // The file's keys in the order they were written, with their comments. Throws an IllegalArgumentException if it isn't TOML
    public static CommentedConfig read(String toml) {
        // the parser doesn't say where it stopped, but it reads one character at a time
        var reader = new StringReader(toml) {
            int count;

            @Override
            public int read() throws IOException {
                count++;
                return super.read();
            }
        };
        try {
            var config = TomlFormat.newConfig(LinkedHashMap::new);
            TomlFormat.instance().createParser().parse(reader, config, ParsingMode.REPLACE);
            return config;
        } catch (ParsingException e) {
            // without the last character, as that may be the break ending the line
            int line = (int) toml.substring(0, Math.clamp(reader.count - 1, 0, toml.length())).chars().filter(c -> c == '\n').count();
            throw new IllegalArgumentException("line " + (line + 1) + " isn't valid TOML: " + toml.split("\n", -1)[line].strip()
                    + "\n  Check that text is in quotes, and that quotes and brackets are closed, here and on the line above. The parser says: " + e.getMessage(), e);
        }
    }

    // The text of a file read above. Comments after a value move above it, as the library doesn't keep them apart
    public static String write(CommentedConfig config) {
        var writer = new TomlWriter();
        writer.setIndent(IndentStyle.NONE);
        writer.setNewline("\n");
        writer.setWriteTableInlinePredicate(_ -> false); // or empty ones, such as a component without settings, move out of their place
        // with an empty line above each part, or above its comments
        return writer.writeToString(config).strip().replaceAll("\n+((?:#.*\n)*\\[\\[)", "\n\n$1") + "\n";
    }

    // One table over another: what both have is taken from over, but for tables, which go together the same way
    public static CommentedConfig merge(Config under, Config over) {
        var merged = TomlFormat.newConfig(LinkedHashMap::new);
        for (var entry : under.entrySet()) merged.set(List.of(entry.getKey()), entry.getValue());
        for (var entry : over.entrySet()) {
            var key = List.of(entry.getKey());
            merged.set(key, merged.get(key) instanceof Config old && entry.getValue() instanceof Config own ? merge(old, own) : entry.getValue());
        }
        return merged;
    }

    // A table, list or text with every {placeholder} in it, keys too, replaced by what named gives for its name. Text that is nothing but a placeholder
    // becomes the value as it is, such as a number
    public static Object fill(Object value, Function<String, Object> named) {
        if (value instanceof Config config) {
            var filled = TomlFormat.newConfig(LinkedHashMap::new);
            for (var entry : config.entrySet()) filled.set(List.of(fill(entry.getKey(), named).toString()), fill(entry.getValue(), named));
            return filled;
        }
        if (value instanceof List<?> list) return list.stream().map(each -> fill(each, named)).toList();
        if (!(value instanceof String text)) return value;
        var placeholder = PLACEHOLDER.matcher(text);
        if (placeholder.matches()) return named.apply(placeholder.group(1));
        return placeholder.reset().replaceAll(match -> Matcher.quoteReplacement(named.apply(match.group(1)).toString()));
    }

    // Points out the name that was likely meant or, if none is close, what there is to pick from
    public static String suggest(String given, Collection<String> known) {
        var closest = known.stream().min(Comparator.comparingInt(name -> distance(given, name)));
        if (closest.isPresent() && distance(given, closest.get()) <= Math.min(2, given.length() / 2)) return " Did you mean \"" + closest.get() + "\"?";
        return known.size() > 40 ? "" : " It can be " + String.join(", ", new TreeSet<>(known));
    }

    // How many letters have to be added, removed or replaced to turn one name into another (Levenshtein)
    public static int distance(String from, String to) {
        int[] row = new int[to.length() + 1];
        for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= from.length(); i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j < row.length; j++) {
                int replaced = diagonal + (from.charAt(i - 1) == to.charAt(j - 1) ? 0 : 1);
                diagonal = row[j];
                row[j] = Math.min(replaced, Math.min(row[j], row[j - 1]) + 1);
            }
        }
        return row[to.length()];
    }

    // A table's keys, each taken once, so those left over at the end are ones nothing reads. A null default makes a key required
    public static final class Table {

        private String where; // what errors start with
        private final Table file; // the top of the file, or null if this is it
        private final String top; // where the top of the file's keys go, such as "above [blocks] and every [[part]]"
        private final String kind; // what this table is, for keys of the top of the file written in it, such as "parts"
        private final Map<String, Object> left = new LinkedHashMap<>(); // in the order of the file
        private final Set<String> known = new HashSet<>(); // every key asked for, there or not

        // The top of a file
        public Table(Config config, String top) {
            this("", null, top, "", config);
        }

        private Table(String where, Table file, String top, String kind, Config config) {
            this.where = where;
            this.file = file;
            this.top = top;
            this.kind = kind;
            for (var entry : config.entrySet()) left.put(entry.getKey(), entry.getValue());
        }

        // The same with every key still in it, for what is read more than once
        public Table copy() {
            var copy = new Table(where, file, top, kind, TomlFormat.newConfig(LinkedHashMap::new));
            copy.left.putAll(left);
            return copy;
        }

        // Leaves keys to what else reads the file
        public void skip(String... keys) {
            for (var key : keys) if (has(key)) left.remove(key);
        }

        public IllegalArgumentException error(String key, String problem) {
            // TOML puts every key below a [table] into it, which is easy to miss
            var misplaced = file != null && file.known.contains(key) ? ". It belongs at the top of the file, " + top : "";
            return new IllegalArgumentException(where + key + " " + problem + misplaced);
        }

        // One of these by its name in lowercase
        public <T extends Enum<T>> T choice(String key, T[] values) {
            return choice(key, string(key, null), values);
        }

        // One or several of them
        public <T extends Enum<T>> Set<T> choices(String key, T[] values) {
            return strings(key, null).stream().map(name -> choice(key, name, values)).collect(Collectors.toUnmodifiableSet());
        }

        private <T extends Enum<T>> T choice(String key, String name, T[] values) {
            var names = Arrays.stream(values).map(value -> value.name().toLowerCase(Locale.ROOT)).toList();
            if (!names.contains(name)) throw error(key, "is \"" + name + "\", which isn't one of its choices." + suggest(name, names));
            return values[names.indexOf(name)];
        }

        // A required key's error, naming a key left in the table that is likely it, misspelled
        public IllegalArgumentException missing(String key, String problem) {
            var typo = left.keySet().stream().filter(other -> distance(key, other) <= Math.min(2, key.length() / 2)).findFirst();
            return error(key, problem + typo.map(other -> ". Is \"" + other + "\" meant to be it?").orElse(""));
        }

        public void finish() {
            for (var key : left.keySet()) throw error(key, file != null && file.known.contains(key) ? "isn't a setting of " + kind : "isn't a known setting." + suggest(key, known));
        }

        // What errors start with, such as "part trunk: "
        public void where(String where) {
            this.where = where;
        }

        // The keys not read yet, in the order of the file
        public List<String> keys() {
            return List.copyOf(left.keySet());
        }

        // A value without reading it, or null
        public Object peek(String key) {
            return left.get(key);
        }

        public boolean has(String key) {
            known.add(key);
            return left.containsKey(key);
        }

        // Whether a key is a table, rather than one value or a list
        public boolean isTable(String key) {
            return has(key) && left.get(key) instanceof Config;
        }

        public Object take(String key, Object fallback) {
            var value = has(key) ? left.remove(key) : fallback;
            if (value == null) throw missing(key, file == null ? "is missing. It goes at the top of the file, " + top : "is missing");
            return value;
        }

        public float number(String key, Property property) {
            return has(key) ? check(key, take(key, null), property) : property.value();
        }

        // A number without a default; the property only gives its limits
        public float required(String key, Property property) {
            if (!has(key)) throw missing(key, "is missing. It has to be a number from " + text(property.min()) + " to " + text(property.max()));
            return number(key, property);
        }

        // A number without limits. A null default makes the key required
        public float anyNumber(String key, Float fallback) {
            var value = take(key, fallback);
            if (value instanceof Number number) return number.floatValue();
            throw error(key, "has to be a number, but is " + quoted(value));
        }

        private float check(String key, Object value, Property property) {
            if (value instanceof Number given) {
                float number = given.floatValue();
                if (number >= property.min() && number <= property.max() && (!property.whole() || number % 1 == 0)) return number;
            }
            throw error(key, "has to be a " + (property.whole() ? "whole number" : "number") + " from " + text(property.min()) + " to " + text(property.max()) + ", but is " + quoted(value));
        }

        private static String text(float number) {
            return number % 1 == 0 ? String.valueOf((int) number) : String.valueOf(number);
        }

        // The way a file spells a value, so 4 and "4" look different
        public static String quoted(Object value) {
            return value instanceof String ? "\"" + value + "\"" : value instanceof Config ? "a table" : String.valueOf(value);
        }

        // The default may be below min, for settings that are off unless given
        public int whole(String key, Integer fallback, int min) {
            if (!has(key) && fallback != null) return fallback;
            var value = take(key, null);
            if (value instanceof Integer number && number >= min) return number;
            throw error(key, "has to be a whole number, " + min + " or more, but is " + quoted(value));
        }

        public boolean flag(String key, boolean fallback) {
            var value = take(key, fallback);
            if (value instanceof Boolean flag) return flag;
            throw error(key, "has to be true or false, but is " + quoted(value));
        }

        public String string(String key, String fallback) {
            var value = take(key, fallback);
            if (value instanceof String string) return string;
            throw error(key, "has to be text in quotes, but is " + quoted(value));
        }

        // A color written like "#ff8800", as 0xRRGGBB
        public int color(String key, String fallback) {
            var color = string(key, fallback);
            if (!color.matches("#[0-9a-fA-F]{6}")) throw error(key, "has to be a color like \"#ff8800\", but is \"" + color + "\"");
            return Integer.parseInt(color.substring(1), 16);
        }

        // A list of count colors
        public List<Integer> colors(String key, int count) {
            var colors = strings(key, null);
            if (colors.size() != count || !colors.stream().allMatch(color -> color.matches("#[0-9a-fA-F]{6}"))) throw error(key, "has to be " + count + " colors like \"#ff8800\", but is " + colors);
            return colors.stream().map(color -> Integer.parseInt(color.substring(1), 16)).toList();
        }

        // One string or a list of them
        public List<String> strings(String key, List<String> fallback) {
            List<String> strings = new ArrayList<>();
            var value = take(key, fallback);
            for (var item : value instanceof List<?> list ? list : List.of(value)) {
                if (!(item instanceof String string)) throw error(key, "has to be text in quotes, or a list of it, but has " + quoted(item));
                strings.add(string);
            }
            return List.copyOf(strings);
        }

        // [min, max], or one number for both
        public Range range(String key, Property limits) {
            var value = take(key, null);
            if (!(value instanceof List<?> list)) return new Range(check(key, value, limits), check(key, value, limits));
            if (list.size() != 2) throw error(key, "has to be one number or two, [min, max], but is " + value);
            float min = check(key, list.get(0), limits), max = check(key, list.get(1), limits);
            if (min > max) throw error(key, "has to have its smaller number first, but is " + value);
            return new Range(min, max);
        }

        public Table table(String key) {
            return table(key, "[" + key + "]");
        }

        // A table written as [key] or inline, as key = { ... }, which is a kind of thing
        public Table table(String key, String kind) {
            var value = take(key, null);
            if (value instanceof Config config) return new Table(where + key + ": ", root(), top, kind, config);
            throw error(key, "has to be a table, written as [" + key + "] or " + key + " = { ... }, but is " + quoted(value));
        }

        // Every [[key]] or those of a list, and of one alone just [key] or key = { ... }
        public List<Table> tables(String key) {
            if (peek(key) instanceof Config) return List.of(table(key));
            List<Table> tables = new ArrayList<>();
            if (!(take(key, List.of()) instanceof List<?> list)) throw error(key, listed(key));
            for (var value : list) {
                if (!(value instanceof Config config)) throw error(key, listed(key));
                tables.add(new Table(where + key + " number " + (tables.size() + 1) + ": ", root(), top, key + "s", config));
            }
            return tables;
        }

        // Everything in a list, or the one thing there is instead, each a table. One that is a value by itself is a table with just the key called alone,
        // unless that is null
        public List<Table> entries(String key, String alone) {
            if (!(peek(key) instanceof List<?> list)) return has(key) ? List.of(entry(key, alone)) : List.of();
            if (alone == null) return tables(key);
            take(key, null);
            List<Table> entries = new ArrayList<>();
            for (var value : list) entries.add(new Table(where + key + " number " + (entries.size() + 1) + ": ", root(), top, key, value instanceof Config config ? config : alone(alone, value)));
            return entries;
        }

        public Table entry(String key, String alone) {
            return isTable(key) || alone == null ? table(key) : new Table(where + key + ": ", root(), top, "[" + key + "]", alone(alone, take(key, null)));
        }

        // A cube, whose keys the engine reads. What is left in this table are its traits
        public ModelCube cube() {
            for (var corner : List.of("from", "to")) if (!has(corner)) throw missing(corner, "is missing. It has to be a corner of the cube, like [0, 0, 0]");
            known.addAll(ModelCube.KEYS);
            var config = TomlFormat.newConfig(LinkedHashMap::new);
            left.forEach((key, value) -> config.set(List.of(key), value));
            try {
                var cube = ModelCube.of(config);
                left.keySet().retainAll(cube.traits().valueMap().keySet());
                return cube;
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(where + e.getMessage(), e);
            }
        }

        // The traits of one of its faces
        public Table face(String name, ModelCube.Face face) {
            var table = new Table(where + name + ": ", root(), top, "faces", face.traits());
            table.known.addAll(ModelCube.FACE_KEYS);
            return table;
        }

        private static Config alone(String key, Object value) {
            var config = TomlFormat.newConfig(LinkedHashMap::new);
            config.set(key, value);
            return config;
        }

        private static String listed(String key) {
            return "has to be written as [[" + key + "]], with two brackets, or as a list, " + key + " = [{ ... }]";
        }

        private Table root() {
            return file == null ? this : file;
        }

        // A list of count numbers, such as [x, y, z]
        public float[] numbers(String key, float[] fallback, String shape) {
            if (!has(key) && fallback != null) return fallback;
            var value = take(key, null);
            if (value instanceof List<?> list && list.size() == count(shape) && list.stream().allMatch(Number.class::isInstance)) {
                float[] numbers = new float[list.size()];
                for (int i = 0; i < numbers.length; i++) numbers[i] = ((Number) list.get(i)).floatValue();
                return numbers;
            }
            throw error(key, "has to be " + count(shape) + " numbers, " + shape + ", but is " + quoted(value));
        }

        // How many numbers a shape such as [x, y, z] has
        private static int count(String shape) {
            return shape.split(",").length;
        }

        // What a tag written like my_mod:wooded names
        public Identifier tag(String key, String tag) {
            if (!tag.matches("[^:#]+:[^:#]+")) throw error(key, "has \"" + tag + "\", but a tag is a namespace and a name, like \"my_mod:wooded\"");
            return Identifier.fromString(tag, "tag");
        }

        // Everything a key names: one by one, several with a * for any letters, or all of a tag as #my_mod:logs. A ? after any of them lets
        // there be none, as what only some materials or mods have
        public <T extends Tagged> Set<T> named(String key, String type, Registry<T> registry) {
            return named(key, strings(key, null), type, registry);
        }

        // The same of names got otherwise, such as those a table has as its keys
        public <T extends Tagged> Set<T> named(String key, List<String> names, String type, Registry<T> registry) {
            Set<T> named = new LinkedHashSet<>();
            for (var name : names) {
                if (!name.startsWith("#")) {
                    named.addAll(matching(key, name, type, registry));
                    continue;
                }
                boolean optional = name.endsWith("?");
                var tag = tag(key, name.substring(1, name.length() - (optional ? 1 : 0)));
                var tagged = registry.getRegistryContents().values().stream().filter(value -> value.is(tag)).toList();
                if (tagged.isEmpty() && !optional) throw error(key, "has \"" + name + "\", but no " + type.replace('_', ' ') + " is in that tag. Is it misspelled?");
                named.addAll(tagged);
            }
            return Collections.unmodifiableSet(named);
        }

        // What one name without a # is, as above
        public <T> List<T> matching(String key, String name, String type, Registry<T> registry) {
            boolean optional = name.endsWith("?");
            var wanted = optional ? name.substring(0, name.length() - 1) : name;
            if (!wanted.contains("*") && !(optional && registry.get(Identifier.fromString(wanted, type)) == null)) return List.of(registered(key, wanted, type, registry));
            if (!wanted.matches("[^:]+:[^:]+")) throw error(key, "has \"" + name + "\", which needs the namespace it is from, like \"" + namespaceOf(name, registry) + ":" + name + "\"");
            var pattern = Pattern.compile(Pattern.quote(wanted).replace("*", "\\E.*\\Q"));
            List<T> matching = new ArrayList<>();
            registry.getRegistryContents().forEach((identifier, value) -> {
                if (pattern.matcher(identifier.namespace() + ":" + identifier.name()).matches()) matching.add(value);
            });
            if (matching.isEmpty() && !optional) throw error(key, "has \"" + name + "\", which no " + type.replace('_', ' ') + "'s name is like. Is it misspelled?");
            return matching;
        }

        // The namespace a name without one likely needs: that of what has the name, or else of anything there is
        private static String namespaceOf(String name, Registry<?> registry) {
            var known = registry.getRegistryContents().keySet();
            return known.stream().filter(identifier -> identifier.name().equals(name)).findFirst().or(() -> known.stream().findFirst()).map(Identifier::namespace).orElse("my_mod");
        }

        // What an identifier names. It may leave out the type (my_mod:oak_log)
        public <T> T registered(String key, String identifier, String type, Registry<T> registry) {
            int parts = identifier.split(":").length;
            if (parts == 1) throw error(key, "is \"" + identifier + "\", which needs the namespace it is from, like \"" + namespaceOf(identifier, registry) + ":" + identifier + "\"");
            var value = parts <= 3 ? registry.get(Identifier.fromString(identifier, type)) : null;
            if (value != null) return value;
            var names = registry.getRegistryContents().keySet().stream().map(name -> name.namespace() + ":" + name.name()).toList();
            throw error(key, "is \"" + identifier + "\", but there is no " + type.replace('_', ' ') + " of that name." + suggest(identifier, names));
        }
    }
}
