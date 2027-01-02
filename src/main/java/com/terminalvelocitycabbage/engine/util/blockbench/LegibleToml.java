package com.terminalvelocitycabbage.engine.util.blockbench;

import com.electronwill.nightconfig.core.Config;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

// Writes converted files the way they are written by hand: a [table] for each bone, and a line for each cube or keyframe in it
final class LegibleToml {

    private LegibleToml() {
    }

    // depth is how many names a [table] has at most, like 2 for [bone.head]. What is in those is written in braces
    static String write(Config config, int depth) {
        var text = new StringBuilder();
        write(config, "", depth, text);
        return text.toString();
    }

    private static void write(Config config, String path, int depth, StringBuilder text) {
        var values = config.valueMap().entrySet().stream().filter(entry -> !isTable(entry.getValue(), depth)).toList();
        boolean groups = values.isEmpty() && config.valueMap().values().stream().anyMatch(value -> isTable(value, depth)); // only holds other tables
        if (!path.isEmpty() && !groups) text.append(text.isEmpty() ? "" : "\n").append("[").append(path).append("]\n");
        for (var entry : values) text.append(key(entry.getKey())).append(" = ").append(entry.getValue() instanceof List<?> list && list.size() > 1 && list.getFirst() instanceof Config ? lines(list) : value(entry.getValue())).append("\n");
        config.valueMap().forEach((key, value) -> {
            if (isTable(value, depth)) write((Config) value, (path.isEmpty() ? "" : path + ".") + key(key), depth - 1, text);
        });
    }

    private static boolean isTable(Object value, int depth) {
        return value instanceof Config && depth > 0;
    }

    private static String lines(List<?> tables) {
        return tables.stream().map(table -> "    " + value(table) + ",\n").collect(Collectors.joining("", "[\n", "]"));
    }

    private static String value(Object value) {
        return switch (value) {
            case Config table -> table.isEmpty() ? "{}" : table.valueMap().entrySet().stream().map(entry -> key(entry.getKey()) + " = " + value(entry.getValue())).collect(Collectors.joining(", ", "{ ", " }"));
            case List<?> list -> list.stream().map(LegibleToml::value).collect(Collectors.joining(", ", "[", "]"));
            case Number number -> number(number);
            case String text -> "\"" + text + "\"";
            default -> value.toString();
        };
    }

    // Without the digits floating point errors leave, and as a whole number if it is one
    static String number(Number number) {
        var rounded = new BigDecimal(number.toString()).setScale(4, RoundingMode.HALF_EVEN).stripTrailingZeros();
        return rounded.signum() == 0 ? "0" : rounded.toPlainString();
    }

    private static String key(String key) {
        return key.matches("[A-Za-z_][A-Za-z0-9_-]*") ? key : "\"" + key + "\"";
    }
}
