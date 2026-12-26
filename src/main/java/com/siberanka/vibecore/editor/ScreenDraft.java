package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.cursor.ScreenDefinition;
import com.siberanka.vibecore.cursor.ScreenParser;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The changes the in-game builder makes to the text of a screen file: widgets, their rectangles and order, tabs
 * and templates. Nothing here needs a server, and every result is checked with the screen parser before it is
 * saved.
 */
final class ScreenDraft {

    /** The top of a screen with tabs belongs to the tab bar. */
    private static final double TAB_BAR = 0.15;
    private static final double MIN_SIZE = 0.02;
    /** The widget types the builder can add, in the order it offers them. */
    static final List<String> TYPES = List.of("label", "button", "toggle", "slider", "progress", "list",
            "text-input", "image", "modal");

    private ScreenDraft() {
    }

    /**
     * A widget of the file.
     *
     * @param path   where it is in the document
     * @param parent the key of the modal it belongs to, or null
     */
    record Widget(String key, String type, List<Object> path, String parent, Map<String, Object> fields) {

        double number(String field) {
            return fields.get(field) instanceof Number number ? number.doubleValue() : 0;
        }

        String text(String field) {
            return fields.get(field) == null ? "" : String.valueOf(fields.get(field));
        }
    }

    /** Every widget, a modal directly followed by its parts. */
    static List<Widget> widgets(String text) throws MenuFile.Refused {
        List<Widget> widgets = new ArrayList<>();
        collect(widgets, YamlEdit.get(text, List.of("elements")), List.of("elements"), null);
        return widgets;
    }

    private static void collect(List<Widget> widgets, Object raw, List<Object> path, String parent) {
        if (!(raw instanceof List<?> list)) {
            return;
        }
        for (int index = 0; index < list.size(); index++) {
            if (!(list.get(index) instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> fields = new LinkedHashMap<>();
            map.forEach((key, value) -> fields.put(String.valueOf(key), value));
            List<Object> at = join(path, index);
            String type = fields.get("type") == null ? "button" : String.valueOf(fields.get("type"));
            String key = String.valueOf(fields.get("key"));
            widgets.add(new Widget(key, type, at, parent, fields));
            if (type.equals("modal") && parent == null) {
                collect(widgets, fields.get("elements"), join(at, "elements"), key);
            }
        }
    }

    private static List<Object> join(List<Object> path, Object step) {
        List<Object> joined = new ArrayList<>(path);
        joined.add(step);
        return joined;
    }

    static Widget widget(String text, String key) throws MenuFile.Refused {
        return widgets(text).stream().filter(widget -> widget.key().equals(key)).findFirst()
                .orElseThrow(() -> new MenuFile.Refused("the widget is gone"));
    }

    /** Sets or, with a null value, removes one field of a widget. */
    static String set(String text, String key, String field, Object value) throws MenuFile.Refused {
        Widget widget = widget(text, key);
        if (value == null && !widget.fields().containsKey(field)) {
            return text;
        }
        return YamlEdit.set(text, join(widget.path(), field), value);
    }

    private static boolean tabbed(String text) throws MenuFile.Refused {
        return YamlEdit.get(text, List.of("tabs")) instanceof List<?> tabs && !tabs.isEmpty();
    }

    static double round(double value) {
        return Math.round(value * 10_000) / 10_000.0;
    }

    static double snap(double value, double grid) {
        return grid <= 0 ? round(value) : round(Math.round(value / grid) * grid);
    }

    /** The smallest top edge of a widget: below the tab bar at the root of a screen with tabs. */
    private static double top(String text, Widget widget) throws MenuFile.Refused {
        return widget.parent() == null && !widget.type().equals("modal") && tabbed(text) ? TAB_BAR : 0;
    }

    /** Moves and resizes a widget, kept inside its screen or modal. */
    static String bounds(String text, String key, double x, double y, double width, double height)
            throws MenuFile.Refused {
        Widget widget = widget(text, key);
        double top = top(text, widget);
        width = round(Math.clamp(width, MIN_SIZE, 1));
        height = round(Math.clamp(height, MIN_SIZE, 1 - top));
        x = round(Math.clamp(x, 0, 1 - width));
        y = round(Math.clamp(y, top, 1 - height));
        width = Math.min(width, 1 - x);
        height = Math.min(height, 1 - y);
        double[] wanted = {x, y, width, height};
        String[] fields = {"x", "y", "width", "height"};
        for (int index = 0; index < 4; index++) {
            if (wanted[index] != widget.number(fields[index])) {
                text = set(text, key, fields[index], wanted[index]);
            }
        }
        if (widget.type().equals("list") && height != widget.number("height")) {
            int rows = Math.max(1, (int) widget.number("rows-visible"));
            text = set(text, key, "row-height", Math.floor(height / rows * 10_000) / 10_000);
        }
        return text;
    }

    /** A step of the grid along one axis or size: {@code what} is x, y, width or height. */
    static String nudge(String text, String key, String what, int steps, double grid) throws MenuFile.Refused {
        Widget widget = widget(text, key);
        Map<String, Double> values = new LinkedHashMap<>();
        for (String field : List.of("x", "y", "width", "height")) {
            values.put(field, widget.number(field));
        }
        values.merge(what, steps * grid, Double::sum);
        return bounds(text, key, values.get("x"), values.get("y"), values.get("width"), values.get("height"));
    }

    /** Centres a widget on a point of the screen, on the grid. */
    static String place(String text, String key, double u, double v, double grid) throws MenuFile.Refused {
        Widget widget = widget(text, key);
        if (widget.parent() != null) {
            Widget modal = widget(text, widget.parent());
            u = (u - modal.number("x")) / modal.number("width");
            v = (v - modal.number("y")) / modal.number("height");
        }
        double width = widget.number("width");
        double height = widget.number("height");
        return bounds(text, key, snap(u - width / 2, grid), snap(v - height / 2, grid), width, height);
    }

    /** Draws a widget one step further forward or back among its siblings. */
    static String order(String text, String key, int direction) throws MenuFile.Refused {
        Widget widget = widget(text, key);
        int index = (Integer) widget.path().getLast();
        List<Object> list = widget.path().subList(0, widget.path().size() - 1);
        int size = ((List<?>) YamlEdit.get(text, list)).size();
        int other = index + direction;
        return other < 0 || other >= size ? text : YamlEdit.swap(text, list, index, other);
    }

    static String remove(String text, String key) throws MenuFile.Refused {
        Widget widget = widget(text, key);
        return YamlEdit.set(text, widget.path(), null);
    }

    /** A key no widget, list entry or modal part of the screen has yet. */
    static String freeKey(String text, String wanted) throws MenuFile.Refused {
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (Widget widget : widgets(text)) {
            taken.add(widget.key());
            if (widget.fields().get("entries") instanceof List<?> entries) {
                entries.forEach(entry -> {
                    if (entry instanceof Map<?, ?> map) {
                        taken.add(String.valueOf(map.get("key")));
                    }
                });
            }
        }
        String base = wanted.replaceAll("-[0-9]+$", "");
        if (!taken.contains(wanted)) {
            return wanted;
        }
        int number = 2;
        while (taken.contains(base + "-" + number)) {
            number++;
        }
        return base + "-" + number;
    }

    /** A copy of a widget a grid step below and right of it; modals get copies of their parts too. */
    static Result<String> duplicate(String text, String key, double grid) throws MenuFile.Refused {
        Widget widget = widget(text, key);
        Map<String, Object> copy = new LinkedHashMap<>(widget.fields());
        String fresh = freeKey(text, widget.key());
        copy.put("key", fresh);
        if (copy.get("elements") instanceof List<?> || copy.get("entries") instanceof List<?>) {
            String field = copy.containsKey("elements") ? "elements" : "entries";
            List<Object> parts = new ArrayList<>();
            for (Object part : (List<?>) copy.get(field)) {
                Map<Object, Object> renamed = new LinkedHashMap<>((Map<?, ?>) part);
                renamed.put("key", fresh + "." + renamed.get("key"));
                parts.add(renamed);
            }
            copy.put(field, parts);
        }
        String added = YamlEdit.append(text, widget.path().subList(0, widget.path().size() - 1), copy);
        return Result.accepted(nudge(nudge(added, fresh, "x", 1, grid), fresh, "y", 1, grid));
    }

    /** The first declared variable of a type, in key order; text inputs need one of a player. */
    static String variable(Map<Identifier, VariableDefinition> variables, VariableType type, boolean playerBound) {
        return variables.values().stream()
                .filter(definition -> definition.type() == type && (!playerBound || definition.scope().playerBound()))
                .map(definition -> definition.key().toString()).sorted(Comparator.naturalOrder())
                .filter(key -> !key.startsWith("vibecore:shop")).findFirst().orElse(null);
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((String) pairs[index], pairs[index + 1]);
        }
        return map;
    }

    /**
     * Adds a widget of a type at the first free place.
     *
     * @param parent the modal to add to, or null for the screen
     * @param text2  the words of a new widget
     * @return the new text and the key of the widget, or a refusal when a needed variable is not declared
     */
    static Added add(String text, String type, String parent, String name,
                     Map<Identifier, VariableDefinition> variables) throws MenuFile.Refused {
        return add(text, type, parent, new Words(name, "on", "off", "close"), variables);
    }

    static Added add(String text, String type, String parent, Words said,
                     Map<Identifier, VariableDefinition> variables) throws MenuFile.Refused {
        String words = said.name();
        if (parent != null && type.equals("modal")) {
            throw new MenuFile.Refused("a modal cannot hold a modal");
        }
        String kind = type.equals("image") ? "label" : type;
        String key = freeKey(text, type);
        Map<String, Object> widget = map("key", key);
        if (!kind.equals("button")) {
            widget.put("type", kind);
        }
        double width = 0.4;
        double height = switch (type) {
            case "slider", "progress" -> 0.18;
            case "list" -> 0.36;
            case "modal" -> 0.6;
            case "image" -> 0.24;
            default -> 0.12;
        };
        if (type.equals("modal")) {
            width = 0.7;
        }
        widget.put("x", 0.0);
        widget.put("y", 0.0);
        widget.put("width", width);
        widget.put("height", height);
        switch (type) {
            case "label", "image" -> widget.put("text", words);
            case "button" -> {
                widget.put("text", "<white>" + words);
                widget.put("hover-text", "<yellow>" + words);
                widget.put("click", new ArrayList<>());
            }
            case "toggle" -> {
                widget.put("var", needed(variables, VariableType.BOOLEAN, false));
                widget.put("text-on", "<green>" + words + ": " + said.on());
                widget.put("text-off", "<gray>" + words + ": " + said.off());
            }
            case "slider" -> {
                String variable = needed(variables, VariableType.NUMBER, false);
                widget.put("var", variable);
                widget.put("min", 0);
                widget.put("max", 10);
                widget.put("step", 1);
                widget.put("text", "<aqua>" + words + " <var:" + variable + ">");
            }
            case "progress" -> {
                widget.put("value", map("data", "health"));
                widget.put("min", 0);
                widget.put("max", 20);
                widget.put("text", "<gray>{percent}");
            }
            case "list" -> {
                widget.put("rows-visible", 3);
                widget.put("row-height", 0.12);
                List<Object> entries = new ArrayList<>();
                for (int row = 1; row <= 3; row++) {
                    entries.add(map("key", key + ".row-" + row, "text", words + " " + row));
                }
                widget.put("entries", entries);
            }
            case "text-input" -> {
                String variable = needed(variables, VariableType.TEXT, true);
                widget.put("var", variable);
                widget.put("text", "<white>" + words + ": {value}");
                widget.put("prompt", "<yellow>" + words);
            }
            default -> {
                widget.put("dismiss-outside", true);
                widget.put("elements", new ArrayList<>(List.of(map("key", freeKey(text, key + ".close"), "x", 0.2,
                        "y", 0.7, "width", 0.6, "height", 0.2, "text", "<white>" + said.close(),
                        "click", List.of(map("emit", map("type", "modal", "close", "true")))))));
            }
        }
        List<Object> list = parent == null ? List.of("elements") : join(widget(text, parent).path(), "elements");
        String added = YamlEdit.append(text, list, widget);
        double[] at = free(added, key, width, height);
        return new Added(bounds(added, key, at[0], at[1], width, height), key);
    }

    /** The words a new widget starts with, in the builder's language. */
    record Words(String name, String on, String off, String close) {
    }

    record Added(String text, String key) {
    }

    private static String needed(Map<Identifier, VariableDefinition> variables, VariableType type,
                                 boolean playerBound) throws MenuFile.Refused {
        String variable = variable(variables, type, playerBound);
        if (variable == null) {
            throw new MenuFile.Refused("declare a " + (playerBound ? "player " : "") + type.key()
                    + " variable in variables.yml first");
        }
        return variable;
    }

    /** The first place, row by row, where the new widget covers none of its siblings; the middle otherwise. */
    private static double[] free(String text, String key, double width, double height) throws MenuFile.Refused {
        Widget added = widget(text, key);
        double top = top(text, added);
        List<Widget> siblings = widgets(text).stream().filter(other -> !other.key().equals(key)
                && java.util.Objects.equals(other.parent(), added.parent()) && !other.type().equals("modal")).toList();
        for (double y = top + 0.04; y + height <= 1; y += 0.04) {
            for (double x = 0.04; x + width <= 1; x += 0.02) {
                double left = x;
                double upper = y;
                if (siblings.stream().noneMatch(other -> left < other.number("x") + other.number("width")
                        && other.number("x") < left + width && upper < other.number("y") + other.number("height")
                        && other.number("y") < upper + height)) {
                    return new double[] {round(x), round(y)};
                }
            }
        }
        return new double[] {round((1 - width) / 2), round(Math.max(top, (1 - height) / 2))};
    }

    // ------------------------------------------------------------------ tabs

    static List<Map<String, Object>> tabs(String text) throws MenuFile.Refused {
        List<Map<String, Object>> tabs = new ArrayList<>();
        if (YamlEdit.get(text, List.of("tabs")) instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> map) {
                    Map<String, Object> tab = new LinkedHashMap<>();
                    map.forEach((key, value) -> tab.put(String.valueOf(key), value));
                    tabs.add(tab);
                }
            }
        }
        return tabs;
    }

    /** Adds a tab; with the first one, everything on the screen moves below the tab bar. */
    static String addTab(String text, String label) throws MenuFile.Refused {
        List<Map<String, Object>> tabs = tabs(text);
        int number = tabs.size() + 1;
        String id = "tab-" + number;
        while (hasTab(tabs, id)) {
            id = "tab-" + ++number;
        }
        if (tabs.isEmpty()) {
            for (Widget widget : widgets(text)) {
                if (widget.parent() == null && !widget.type().equals("modal")) {
                    double y = round(TAB_BAR + widget.number("y") * (1 - TAB_BAR));
                    double height = Math.min(round(widget.number("height") * (1 - TAB_BAR)), 1 - y);
                    text = set(text, widget.key(), "y", y);
                    text = set(text, widget.key(), "height", height);
                    if (widget.type().equals("list")) {
                        int rows = Math.max(1, (int) widget.number("rows-visible"));
                        text = set(text, widget.key(), "row-height", Math.floor(height / rows * 10_000) / 10_000);
                    }
                }
            }
        }
        return YamlEdit.append(text, List.of("tabs"), map("id", id, "label", label));
    }

    private static boolean hasTab(List<Map<String, Object>> tabs, String id) {
        return tabs.stream().anyMatch(tab -> id.equals(tab.get("id")));
    }

    /** Removes a tab; its widgets then show on every tab, and switches to it go away. */
    static String removeTab(String text, int index) throws MenuFile.Refused {
        List<Map<String, Object>> tabs = tabs(text);
        String id = String.valueOf(tabs.get(index).get("id"));
        for (Widget widget : widgets(text)) {
            if (id.equals(widget.fields().get("tab"))) {
                text = set(text, widget.key(), "tab", null);
            }
            for (String field : List.of("click", "on-change")) {
                if (widget.fields().get(field) instanceof List<?> chain && chain.removeIf(action -> switchesTo(action,
                        id, tabs.size() == 1))) {
                    text = set(text, widget.key(), field, chain);
                }
            }
        }
        return tabs.size() == 1 ? YamlEdit.set(text, List.of("tabs"), null)
                : YamlEdit.set(text, List.of("tabs", index), null);
    }

    private static boolean switchesTo(Object action, String tab, boolean last) {
        if (!(action instanceof Map<?, ?> map) || !(map.get("emit") instanceof Map<?, ?> emit)) {
            return false;
        }
        String type = String.valueOf(emit.get("type"));
        return type.equals("tab:" + tab) || type.equals("tab") && tab.equals(emit.get("id"))
                || last && (type.equals("next-tab") || type.equals("previous-tab"));
    }

    // ------------------------------------------------------------------ colours and themes

    private static final Pattern LEADING_COLOUR = Pattern.compile(
            "^\\s*<(?:#[0-9a-fA-F]{6}|black|dark_blue|dark_green|dark_aqua|dark_red|dark_purple|gold|gray|dark_gray"
                    + "|blue|green|aqua|red|light_purple|yellow|white|gradient(?::#?[a-zA-Z0-9_]+)+|rainbow)>");
    static final List<String> TEXT_FIELDS = List.of("text", "text-on", "text-off");

    /** The text in another colour: {@code colour} is a MiniMessage colour name or {@code #rrggbb}. */
    static String colour(String words, String colour) {
        String rest = words;
        for (Matcher matcher = LEADING_COLOUR.matcher(rest); matcher.find(); matcher = LEADING_COLOUR.matcher(rest)) {
            rest = rest.substring(matcher.end());
        }
        return "<" + colour + ">" + rest;
    }

    /** A colour set of the builder: the panel background and the accent of titles. */
    record Theme(String id, String background, String accent, String icon) {
    }

    static final List<Theme> THEMES = List.of(
            new Theme("midnight", "#EE131A2B", "#7dd3fc", "blue_concrete"),
            new Theme("slate", "#EE1F2933", "#e2e8f0", "gray_concrete"),
            new Theme("forest", "#EE10261C", "#86efac", "green_concrete"),
            new Theme("crimson", "#EE2A1215", "#fca5a5", "red_concrete"),
            new Theme("amber", "#EE2B1D0E", "#fcd34d", "orange_concrete"),
            new Theme("violet", "#EE1E1533", "#c4b5fd", "purple_concrete"));

    /** Gives a screen the background and accent colour of another theme. */
    static String theme(String text, Theme theme) throws MenuFile.Refused {
        for (Theme other : THEMES) {
            text = text.replace("<" + other.accent() + ">", "<" + theme.accent() + ">");
        }
        return YamlEdit.set(text, List.of("background"), theme.background());
    }

    /**
     * A new screen file from a template: the words and the theme are filled in, and widgets that need a variable
     * are bound to a declared one or left out.
     */
    static String template(String template, Theme theme, Map<String, String> words,
                           Map<Identifier, VariableDefinition> variables) throws MenuFile.Refused {
        String text = template.replace("{background}", theme.background()).replace("{accent}", theme.accent());
        for (Map.Entry<String, String> word : words.entrySet()) {
            text = text.replace("{" + word.getKey() + "}", word.getValue().replace("\\", "").replace("\"", "'"));
        }
        Map<String, String> chosen = new LinkedHashMap<>();
        chosen.put("$boolean", variable(variables, VariableType.BOOLEAN, false));
        chosen.put("$number", variable(variables, VariableType.NUMBER, false));
        chosen.put("$text", variable(variables, VariableType.TEXT, true));
        for (Map.Entry<String, String> entry : chosen.entrySet()) {
            if (entry.getValue() != null) {
                text = text.replace(entry.getKey(), entry.getValue());
                continue;
            }
            List<Widget> using = widgets(text).stream()
                    .filter(widget -> String.valueOf(widget.fields()).contains(entry.getKey())).toList();
            for (Widget widget : using.reversed()) {
                text = remove(text, widget.key());
            }
        }
        return text;
    }

    /** Why a file is not a usable screen, checked without the other design files. */
    static List<Problem> problems(String name, String text) {
        return parse(name, text).problems();
    }

    static Result<ScreenDefinition> parse(String name, String text) {
        List<Problem> problems = new ArrayList<>();
        Map<String, Object> document = CoreStateLoader.parseYaml(text, "screens/" + name + ".yml", problems);
        if (document == null) {
            return Result.rejected(problems);
        }
        return ScreenParser.parse(Identifier.parse("screen", "vibecore:" + name).orThrow(), document);
    }
}
