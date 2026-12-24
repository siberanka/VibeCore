package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.validation.Problem;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Finds edits that add or change a command effect, which the editor refuses
 * unless the server allows it. Every part of a file that runs a command is
 * compared as a whole, so its conditions, costs and the permission of its
 * file cannot be changed either; only how a menu or shop item looks and where
 * it sits may change, and removing it is always fine.
 */
public final class CommandGuard {

    private static final Set<String> PRESENTATION = Set.of("slot", "slots", "material", "amount", "name", "lore",
            "glow", "model", "custom-model-data", "head", "hide-tooltip");
    private static final List<String> GATES = List.of("permission", "open-condition", "open-command");

    private CommandGuard() {
    }

    /** The files of {@code after} that run a command in a way {@code before} did not. */
    public static List<String> added(Map<String, byte[]> before, Map<String, byte[]> after) {
        List<String> added = new ArrayList<>();
        after.forEach((path, content) -> {
            if (!path.endsWith(".yml")) {
                return;
            }
            Map<String, Integer> known = new HashMap<>();
            units(before.get(path)).forEach(unit -> known.merge(unit, 1, Integer::sum));
            for (String unit : units(content)) {
                if (known.merge(unit, -1, Integer::sum) < 0) {
                    added.add(path);
                    return;
                }
            }
        });
        return added;
    }

    /** One canonical text for every part of the document that runs a command. */
    private static List<String> units(byte[] content) {
        if (content == null) {
            return List.of();
        }
        List<Problem> problems = new ArrayList<>();
        String text = new String(content, StandardCharsets.UTF_8);
        Map<String, Object> document = CoreStateLoader.parseYaml(text, "file", problems);
        if (document == null) {
            // what cannot be read is compared as one unit
            return List.of(text);
        }
        StringBuilder gates = new StringBuilder();
        GATES.forEach(gate -> gates.append(canonical(document.get(gate))).append(';'));
        List<String> units = new ArrayList<>();
        document.forEach((key, value) -> {
            if (key.equals("items") && value instanceof Map<?, ?> items) {
                items.values().forEach(item -> unit(units, gates, "item", item));
            } else if (key.equals("pages") && value instanceof Map<?, ?> pages
                    && pages.get("entries") instanceof Map<?, ?> entries) {
                entries.values().forEach(item -> unit(units, gates, "entry", item));
            } else if (runsCommand(value)) {
                units.add(gates + key + ':' + canonical(value));
            }
        });
        return units;
    }

    private static void unit(List<String> units, CharSequence gates, String kind, Object item) {
        if (!runsCommand(item)) {
            return;
        }
        Object behaviour = item;
        if (item instanceof Map<?, ?> section) {
            Map<String, Object> rest = new TreeMap<>();
            section.forEach((key, value) -> {
                if (!PRESENTATION.contains(String.valueOf(key))) {
                    rest.put(String.valueOf(key), value);
                }
            });
            behaviour = rest;
        }
        units.add(gates + kind + ':' + canonical(behaviour));
    }

    private static boolean runsCommand(Object value) {
        if (value instanceof Map<?, ?> map) {
            // every command effect, emit: {type: command}, carries the line to run
            return map.containsKey("run") || map.values().stream().anyMatch(CommandGuard::runsCommand);
        }
        return value instanceof List<?> list && list.stream().anyMatch(CommandGuard::runsCommand);
    }

    /** Key order does not matter, list order does. */
    private static String canonical(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, String> sorted = new TreeMap<>();
            map.forEach((key, child) -> sorted.put(String.valueOf(key), canonical(child)));
            return sorted.toString();
        }
        if (value instanceof List<?> list) {
            return list.stream().map(CommandGuard::canonical).toList().toString();
        }
        String text = String.valueOf(value);
        return text.length() + ":" + text;
    }
}
