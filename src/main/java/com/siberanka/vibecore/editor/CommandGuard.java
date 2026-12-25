package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.validation.Problem;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Finds the edits that could change which command effects run, or who can
 * reach them. Those need {@code editor.allow-command-effects} and the editor
 * admin permission. Reachability is not traced; the rule is deliberately wide:
 * <ul>
 * <li>any change to {@code variables.yml};</li>
 * <li>any change to a file that runs a command, before or after the edit;</li>
 * <li>while any design file runs a command, any change to what another file
 * does: action chains, conditions, permissions and open commands of a menu,
 * or anything in a shop, screen, HUD, popup or hologram file. Such a change
 * could set a variable or open a menu that a command depends on.</li>
 * </ul>
 */
public final class CommandGuard {

    private static final String VARIABLES = "variables.yml";
    private static final List<String> MENU_GATES = List.of("permission", "open-condition", "open-command", "on-open",
            "on-close", "max-quantity");

    private CommandGuard() {
    }

    /** The changed files that need the right to change command effects. */
    public static List<String> affected(Map<String, byte[]> before, Map<String, byte[]> after) {
        boolean anyCommand = before.entrySet().stream().anyMatch(file -> runsCommand(file.getKey(), file.getValue()))
                || after.entrySet().stream().anyMatch(file -> runsCommand(file.getKey(), file.getValue()));
        TreeSet<String> paths = new TreeSet<>(before.keySet());
        paths.addAll(after.keySet());
        List<String> affected = new ArrayList<>();
        for (String path : paths) {
            byte[] old = before.get(path);
            byte[] now = after.get(path);
            if (Arrays.equals(old, now)) {
                continue;
            }
            if (path.equals(VARIABLES) || runsCommand(path, old) || runsCommand(path, now)
                    || anyCommand && path.endsWith(".yml") && !path.startsWith("badges/") && !path.startsWith("assets/")
                    && !behaviour(path, old).equals(behaviour(path, now))) {
                affected.add(path);
            }
        }
        return affected;
    }

    private static Map<String, Object> read(byte[] content) {
        List<Problem> problems = new ArrayList<>();
        return CoreStateLoader.parseYaml(new String(content, StandardCharsets.UTF_8), "file", problems);
    }

    private static boolean runsCommand(String path, byte[] content) {
        if (content == null || !path.endsWith(".yml")) {
            return false;
        }
        Map<String, Object> document = read(content);
        // a file that cannot be read may run anything
        return document == null || runsCommand(document);
    }

    /** Every command effect, {@code emit: {type: command}}, carries the line to run. */
    private static boolean runsCommand(Object value) {
        if (value instanceof Map<?, ?> map) {
            return map.containsKey("run") || map.values().stream().anyMatch(CommandGuard::runsCommand);
        }
        return value instanceof List<?> list && list.stream().anyMatch(CommandGuard::runsCommand);
    }

    /**
     * What a file does, without how it looks: empty for a missing file and for
     * a menu that only shows items.
     */
    private static String behaviour(String path, byte[] content) {
        if (content == null) {
            return "";
        }
        Map<String, Object> document = read(content);
        if (document == null) {
            return new String(content, StandardCharsets.UTF_8);
        }
        if (!path.startsWith("menus/")) {
            return canonical(document);
        }
        List<String> parts = new ArrayList<>();
        MENU_GATES.stream().filter(document::containsKey)
                .forEach(key -> parts.add(key + '=' + canonical(document.get(key))));
        if (document.get("items") instanceof Map<?, ?> items) {
            items.values().forEach(item -> item(parts, "item", item));
        }
        if (document.get("pages") instanceof Map<?, ?> pages && pages.get("entries") instanceof Map<?, ?> entries) {
            entries.values().forEach(item -> item(parts, "entry", item));
        }
        parts.sort(null);
        return parts.isEmpty() ? "" : parts.toString();
    }

    private static void item(List<String> parts, String kind, Object raw) {
        if (!(raw instanceof Map<?, ?> item)) {
            return;
        }
        StringBuilder behaviour = new StringBuilder();
        for (String key : List.of("actions", "visible")) {
            if (item.get(key) != null) {
                behaviour.append(key).append('=').append(canonical(item.get(key)));
            }
        }
        if (item.get("states") instanceof List<?> states) {
            states.forEach(state -> {
                if (state instanceof Map<?, ?> section) {
                    behaviour.append("when=").append(canonical(section.get("when")));
                }
            });
        }
        if (!behaviour.isEmpty()) {
            parts.add(kind + ':' + behaviour);
        }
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
