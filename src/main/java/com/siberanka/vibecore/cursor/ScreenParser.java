package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.menu.MenuEffect;
import com.siberanka.vibecore.project.Identifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads the versioned cursor screen schema without server dependencies. */
public final class ScreenParser {
    static final int MAX_ELEMENTS = 64;
    private static final Set<String> EFFECTS = Set.of("message", "sound", "open", "close", "command");

    private ScreenParser() {
    }

    public static Result<ScreenDefinition> parse(Identifier id, Map<String, ?> document) {
        MapReader reader = MapReader.root(document);
        reader.rejectUnknownKeys(Set.of("schema-version", "width", "height", "distance", "permission",
                "background", "sneak-hint", "elements"));
        required(reader, document, "schema-version");
        reader.integer("schema-version", 1, 1, 1);
        double width = number(reader, document, "width", 0.5, 6);
        double height = number(reader, document, "height", 0.5, 6);
        double distance = number(reader, document, "distance", 1, 5);
        String permission = reader.text("permission", null, 128);
        if (permission != null && !permission.matches("[a-zA-Z0-9_.-]+")) {
            reader.report("permission", "format", "expected a permission node");
        }
        String color = reader.text("background", null, 9);
        Integer background = null;
        if (color != null) {
            if (color.matches("#?[0-9a-fA-F]{8}")) {
                background = Integer.parseUnsignedInt(color.startsWith("#") ? color.substring(1) : color, 16);
            } else {
                reader.report("background", "format", "expected an eight-digit ARGB color");
            }
        }
        String hint = reader.text("sneak-hint", null, 512);
        List<ScreenDefinition.Element> elements = new ArrayList<>();
        List<Problem> problems = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        if (!(document.get("elements") instanceof List<?> entries)) {
            reader.report("elements", "type", "expected an element list");
        } else {
            if (entries.size() > MAX_ELEMENTS) {
                reader.report("elements", "size-limit", "at most " + MAX_ELEMENTS + " elements are allowed");
            }
            for (int i = 0; i < entries.size(); i++) {
                String path = "elements[" + i + "]";
                if (entries.get(i) instanceof Map<?, ?> fields) {
                    elements.add(element(fields, path, keys, problems));
                } else {
                    problems.add(new Problem(path, "type", "expected an element section"));
                }
            }
        }
        problems.addAll(reader.problems());
        return problems.isEmpty()
                ? Result.accepted(new ScreenDefinition(id, width, height, distance, background, permission, hint, elements))
                : Result.rejected(problems);
    }

    private static ScreenDefinition.Element element(Map<?, ?> fields, String path, Set<String> keys,
                                                    List<Problem> problems) {
        MapReader reader = MapReader.root(Map.of(path, fields)).section(path);
        reader.rejectUnknownKeys(Set.of("key", "x", "y", "width", "height", "text", "hover-text",
                "visible", "enabled", "click"));
        required(reader, fields, "key");
        String key = reader.text("key", "", 64);
        if (!key.matches("[a-z0-9_.-]+")) {
            reader.report("key", "format", "expected a lower-case element key");
        } else if (!keys.add(key)) {
            reader.report("key", "duplicate", "element keys must be unique");
        }
        double x = number(reader, fields, "x", 0, 1);
        double y = number(reader, fields, "y", 0, 1);
        double width = number(reader, fields, "width", Double.MIN_VALUE, 1);
        double height = number(reader, fields, "height", Double.MIN_VALUE, 1);
        if (x + width > 1 || y + height > 1 || x >= 1 || y >= 1) {
            reader.report("width", "bounds", "the element rectangle must fit within the panel");
        }
        required(reader, fields, "text");
        String text = reader.text("text", "", 512);
        String hover = reader.text("hover-text", text, 512);
        Condition visible = condition(reader.path("visible"), fields.get("visible"), problems);
        Condition enabled = condition(reader.path("enabled"), fields.get("enabled"), problems);
        Result<List<Action>> parsed = LogicParser.actions(reader.path("click"), fields.get("click"));
        problems.addAll(parsed.problems());
        List<Action> click = parsed.isAccepted() ? parsed.orThrow() : List.of();
        problems.addAll(MenuEffect.validate(reader.path("click"), click, EFFECTS));
        problems.addAll(reader.problems());
        return new ScreenDefinition.Element(key, x, y, width, height, text, hover, visible, enabled, click);
    }

    private static Condition condition(String path, Object raw, List<Problem> problems) {
        if (raw == null) {
            return null;
        }
        Result<Condition> result = LogicParser.condition(path, raw);
        problems.addAll(result.problems());
        return result.isAccepted() ? result.orThrow() : null;
    }

    private static double number(MapReader reader, Map<?, ?> fields, String key, double min, double max) {
        required(reader, fields, key);
        return reader.number(key, min, min, max);
    }

    private static void required(MapReader reader, Map<?, ?> fields, String key) {
        if (fields.get(key) == null) {
            reader.report(key, "missing", "required field");
        }
    }
}
