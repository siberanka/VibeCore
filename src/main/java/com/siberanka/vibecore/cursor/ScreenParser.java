package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.admin.PanelTags;
import com.siberanka.vibecore.runtime.ChatInput;
import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.cursor.ScreenDefinition.Bounds;
import com.siberanka.vibecore.cursor.ScreenDefinition.Button;
import com.siberanka.vibecore.cursor.ScreenDefinition.Element;
import com.siberanka.vibecore.cursor.ScreenDefinition.Entry;
import com.siberanka.vibecore.cursor.ScreenDefinition.Modal;
import com.siberanka.vibecore.cursor.ScreenDefinition.Progress;
import com.siberanka.vibecore.cursor.ScreenDefinition.ScrollList;
import com.siberanka.vibecore.cursor.ScreenDefinition.Slider;
import com.siberanka.vibecore.cursor.ScreenDefinition.Toggle;
import com.siberanka.vibecore.cursor.ScreenDefinition.Widget;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.menu.MenuCatalog;
import com.siberanka.vibecore.menu.MenuEffect;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Reads the versioned cursor screen schema without server dependencies. */
public final class ScreenParser {
    static final int MAX_ELEMENTS = 64;
    private static final int MAX_CONTENT_DISPLAYS = 125;
    private static final int MAX_ENTRIES = 200;
    private static final int MAX_ROWS = 10;
    private static final Set<String> SHARED_EFFECTS = Set.of("message", "sound", "open", "close", "command", "admin",
            "hud-element", "hud-animation");
    private static final Set<String> RECTANGLE = Set.of("type", "key", "x", "y", "width", "height", "tab", "fit-group", "min-scale");
    private static final Map<String, Set<String>> FIELDS = Map.of(
            "button", Set.of("text", "hover-text", "click"),
            "label", Set.of("text"),
            "toggle", Set.of("var", "module", "setting", "text-on", "text-off",
                    "hover-text-on", "hover-text-off", "on-change"),
            "slider", Set.of("var", "min", "max", "step", "text", "hover-text", "on-change"),
            "progress", Set.of("value", "min", "max", "text"),
            "list", Set.of("rows-visible", "row-height", "entries", "source"),
            "text-input", Set.of("var", "text", "prompt", "timeout", "max-length", "pattern"),
            "modal", Set.of("dismiss-outside", "elements"));

    record References(Map<Identifier, VariableDefinition> variables, Set<Identifier> menus,
                      Predicate<String> materialExists, Set<String> commands, Set<String> currencies) {
        References(Map<Identifier, VariableDefinition> variables, Set<Identifier> menus,
                   Predicate<String> materialExists, Set<String> commands) {
            this(variables, menus, materialExists, commands, Set.of());
        }
    }

    private record EffectTarget(String path, String key, String type) {
    }

    private final References references;
    private final List<Problem> problems = new ArrayList<>();
    private final Set<String> keys = new HashSet<>();
    private final Map<String, String> types = new HashMap<>();
    private final List<EffectTarget> targets = new ArrayList<>();
    private int elementCount;
    private int displays;
    private final Set<String> tabIds = new HashSet<>();

    private ScreenParser(References references) {
        this.references = references;
    }

    public static Result<ScreenDefinition> parse(Identifier id, Map<String, ?> document) {
        return parse(id, document, null);
    }

    static Result<ScreenDefinition> parse(Identifier id, Map<String, ?> document, References references) {
        return new ScreenParser(references).screen(id, document);
    }

    private Result<ScreenDefinition> screen(Identifier id, Map<String, ?> document) {
        MapReader reader = MapReader.root(document);
        reader.rejectUnknownKeys(Set.of("schema-version", "width", "height", "distance", "permission",
                "background", "sneak-hint", "elements", "tabs"));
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
        if (hint != null) {
            PanelTags.validate(reader.path("sneak-hint"), hint, problems);
        }
        var tabs = tabs(document);
        displays += tabs.size();
        var elements = elements("elements", document.get("elements"), null);
        if (!tabs.isEmpty()) {
            for (int i = 0; i < elements.size(); i++) {
                Element element = elements.get(i);
                if (element != null && !(element.widget() instanceof Modal)
                        && element.bounds().y() < ScreenDefinition.TAB_BAR_HEIGHT) {
                    reader.report("elements[" + i + "].y", "tab-bar", "the top " + ScreenDefinition.TAB_BAR_HEIGHT
                            + " of a screen with tabs belongs to the tab bar");
                }
            }
        }
        if (elementCount > MAX_ELEMENTS) {
            reader.report("elements", "size-limit", "at most " + MAX_ELEMENTS + " elements including modal children");
        }
        if (displays > MAX_CONTENT_DISPLAYS) {
            reader.report("elements", "display-limit", "at most " + MAX_CONTENT_DISPLAYS + " widget displays");
        }
        for (EffectTarget target : targets) {
            if (target.type().equals("tab") ? !tabIds.contains(target.key()) : !target.type().equals(types.get(target.key()))) {
                problems.add(new Problem(target.path(), "unknown-" + target.type(),
                        "expected the key of a " + target.type() + " in this screen"));
            }
        }
        problems.addAll(reader.problems());
        return problems.isEmpty()
                ? Result.accepted(new ScreenDefinition(id, width, height, distance, background, permission, hint, elements, tabs))
                : Result.rejected(problems);
    }

    private List<ScreenDefinition.Tab> tabs(Map<String, ?> document) {
        if (!document.containsKey("tabs")) {
            return List.of();
        }
        if (!(document.get("tabs") instanceof List<?> list) || list.isEmpty() || list.size() > 12) {
            problems.add(new Problem("tabs", "size", "expected 1 to 12 tabs"));
            return List.of();
        }
        List<ScreenDefinition.Tab> tabs = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            String path = "tabs[" + i + "]";
            if (!(list.get(i) instanceof Map<?, ?> fields)) {
                problems.add(new Problem(path, "type", "expected a tab section"));
                continue;
            }
            MapReader reader = section(path, fields);
            reader.rejectUnknownKeys(Set.of("id", "label", "icon", "permission"));
            String id = text(reader, fields, "id");
            if (!id.matches("[a-z0-9_.-]{1,64}")) {
                reader.report("id", "format", "expected a lower-case tab id");
            } else if (!tabIds.add(id)) {
                reader.report("id", "duplicate", "tab id is already declared");
            }
            String label = text(reader, fields, "label");
            String icon = reader.text("icon", "", 128);
            String permission = reader.text("permission", null, 128);
            if (permission != null && !permission.matches("[a-zA-Z0-9_.-]+")) {
                reader.report("permission", "format", "expected a permission node");
            }
            tabs.add(new ScreenDefinition.Tab(id, label, icon, permission));
            problems.addAll(reader.problems());
        }
        return tabs;
    }

    private ScreenDefinition.TextInput input(MapReader reader, Map<?, ?> fields) {
        Identifier variable = variable(reader, fields, VariableType.TEXT);
        if (variable != null && references != null) {
            VariableDefinition definition = references.variables().get(variable);
            if (definition != null && !definition.scope().playerBound()) {
                reader.report("var", "scope", "expected a player or session variable");
            }
        }
        String label = text(reader, fields, "text");
        String prompt = text(reader, fields, "prompt");
        int timeout = reader.integer("timeout", 30, 1, 120);
        int max = reader.integer("max-length", 64, 1, 256);
        String raw = reader.text("pattern", null, 128);
        java.util.regex.Pattern pattern = null;
        if (raw != null) {
            try {
                pattern = ChatInput.compilePattern(raw);
            } catch (IllegalArgumentException invalid) {
                reader.report("pattern", "format", invalid.getMessage());
            }
        }
        return new ScreenDefinition.TextInput(variable, label, prompt, timeout, max, pattern);
    }

    private List<Element> elements(String path, Object raw, Bounds parent) {
        List<Element> elements = new ArrayList<>();
        List<?> sections = sections(path, raw);
        for (int i = 0; i < sections.size(); i++) {
            String at = path + "[" + i + "]";
            if (sections.get(i) instanceof Map<?, ?> fields) {
                elements.add(element(fields, at, parent));
            } else {
                problems.add(new Problem(at, "type", "expected an element section"));
            }
        }
        return elements;
    }

    private Element element(Map<?, ?> fields, String path, Bounds parent) {
        elementCount++;
        displays++;
        MapReader reader = section(path, fields);
        String type = reader.text("type", "button", 16);
        Set<String> allowed = new HashSet<>(RECTANGLE);
        if (!FIELDS.containsKey(type)) {
            reader.report("type", "unknown-type", "use button, label, toggle, slider, progress, list, modal or text-input");
            type = "button";
        }
        allowed.addAll(FIELDS.get(type));
        if (!type.equals("modal")) {
            allowed.add("visible");
            if (!type.equals("progress") && !type.equals("label")) {
                allowed.add("enabled");
            }
        }
        reader.rejectUnknownKeys(allowed);
        validateTags(path, fields);
        String key = key(reader, fields);
        types.putIfAbsent(key, type);
        double x = number(reader, fields, "x", 0, 1);
        double y = number(reader, fields, "y", 0, 1);
        double width = number(reader, fields, "width", Double.MIN_VALUE, 1);
        double height = number(reader, fields, "height", Double.MIN_VALUE, 1);
        if (x + width > 1 || y + height > 1 || x >= 1 || y >= 1) {
            reader.report("width", "bounds", "the element rectangle must fit within its parent");
        }
        Bounds local = new Bounds(x, y, width, height);
        Bounds bounds = parent == null ? local : local.within(parent);
        Widget widget = switch (type) {
            case "toggle" -> {
                Condition.Fact state = toggleState(reader, fields);
                Identifier var = fields.containsKey("module") || fields.containsKey("setting")
                        ? null : variable(reader, fields, VariableType.BOOLEAN);
                String on = text(reader, fields, "text-on");
                String off = text(reader, fields, "text-off");
                yield new Toggle(var, on, off, reader.text("hover-text-on", on, 512),
                        reader.text("hover-text-off", off, 512), actions(reader, fields, "on-change"), state);
            }
            case "slider" -> {
                Identifier var = variable(reader, fields, VariableType.NUMBER);
                WidgetMath.Range range = range(reader, fields);
                double step = number(reader, fields, "step", Double.MIN_VALUE, Double.MAX_VALUE);
                if ((range.max() - range.min()) / step > 1000) {
                    reader.report("step", "range", "range must contain at most 1000 steps");
                }
                String text = reader.text("text", "", 512);
                var slider = new Slider(var, range, step, text, reader.text("hover-text", text, 512),
                        actions(reader, fields, "on-change"));
                if (slider.hasCaption()) {
                    displays++;
                }
                yield slider;
            }
            case "progress" -> {
                String text = reader.text("text", "", 512);
                if (!text.isEmpty()) {
                    displays++;
                }
                yield new Progress(operand(reader.path("value"), fields.get("value")), range(reader, fields), text);
            }
            case "text-input" -> input(reader, fields);
            case "label" -> new ScreenDefinition.Label(text(reader, fields, "text"));
            case "list" -> scrollList(reader, fields, local, bounds);
            case "modal" -> {
                if (parent != null) {
                    reader.report("type", "depth-limit", "modals are only allowed at the screen root");
                }
                yield new Modal(reader.bool("dismiss-outside", false), parent == null
                        ? elements(reader.path("elements"), fields.get("elements"), bounds) : List.of());
            }
            default -> button(reader, fields);
        };
        Condition visible = condition(reader.path("visible"), fields.get("visible"));
        Condition enabled = condition(reader.path("enabled"), fields.get("enabled"));
        String tab = reader.text("tab", null, 64);
        if (tab != null && !tabIds.contains(tab)) {
            reader.report("tab", "unknown-tab", "expected a declared tab id");
        }
        String fitGroup = reader.text("fit-group", null, 64);
        if (fitGroup != null && !fitGroup.matches("[a-z0-9_.-]+")) {
            reader.report("fit-group", "format", "expected a lower-case group name");
        }
        double minScale = fields.containsKey("min-scale")
                ? number(reader, fields, "min-scale", TextFit.MIN_SCALE, TextFit.MAX_SCALE) : 0;
        problems.addAll(reader.problems());
        return new Element(key, bounds, visible, enabled, widget, tab, fitGroup, minScale);
    }

    private ScrollList scrollList(MapReader reader, Map<?, ?> fields, Bounds local, Bounds bounds) {
        required(reader, fields, "rows-visible");
        int rows = reader.integer("rows-visible", 1, 1, MAX_ROWS);
        double rowHeight = number(reader, fields, "row-height", Double.MIN_VALUE, 1);
        if (rows * rowHeight > Math.nextUp(local.height())) {
            reader.report("row-height", "bounds", "all visible rows must fit within the list rectangle");
        }
        displays += rows;
        String path = reader.path("entries");
        String source = reader.text("source", "", 32);
        boolean panelCatalog = source.equals("panel-catalog");
        if (fields.containsKey("source") && !panelCatalog) {
            reader.report("source", "unknown-value", "expected panel-catalog");
        }
        List<?> sections = panelCatalog && !fields.containsKey("entries")
                ? List.of() : sections(path, fields.get("entries"));
        if (sections.size() > MAX_ENTRIES) {
            reader.report("entries", "size-limit", "at most " + MAX_ENTRIES + " entries are allowed");
        }
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < sections.size(); i++) {
            String at = path + "[" + i + "]";
            if (sections.get(i) instanceof Map<?, ?> entry) {
                MapReader child = section(at, entry);
                validateTags(at, entry);
                child.rejectUnknownKeys(Set.of("key", "text", "hover-text", "visible", "enabled", "click"));
                entries.add(new Entry(key(child, entry), button(child, entry),
                        condition(child.path("visible"), entry.get("visible")),
                        condition(child.path("enabled"), entry.get("enabled"))));
                problems.addAll(child.problems());
            } else {
                problems.add(new Problem(at, "type", "expected a list entry section"));
            }
        }
        double fittedRowHeight = Math.min(rowHeight / local.height(), 1.0 / rows) * bounds.height();
        return new ScrollList(rows, fittedRowHeight, entries, panelCatalog);
    }

    private Condition.Fact toggleState(MapReader reader, Map<?, ?> fields) {
        String name = fields.containsKey("module") ? "module" : "setting";
        if (!fields.containsKey(name)) {
            return null;
        }
        if (fields.containsKey("var") || fields.containsKey("module") && fields.containsKey("setting")) {
            reader.report(name, "exclusive", "use one of var, module or setting");
        }
        Condition state = condition(reader.path(name), Map.of(name, reader.text(name, "", 64)));
        return state instanceof Condition.Fact fact ? fact : null;
    }

    private void validateTags(String path, Map<?, ?> fields) {
        fields.forEach((key, value) -> {
            if (key instanceof String name && (name.startsWith("text") || name.startsWith("hover-text"))
                    && value instanceof String text) {
                PanelTags.validate(path + "." + name, text, problems);
            }
        });
    }

    private List<?> sections(String path, Object raw) {
        if (raw instanceof List<?> list) {
            return list;
        }
        problems.add(new Problem(path, "type", "expected a list of sections"));
        return List.of();
    }

    private String key(MapReader reader, Map<?, ?> fields) {
        required(reader, fields, "key");
        String key = reader.text("key", "", 64);
        if (!key.matches("[a-z0-9_.-]+")) {
            reader.report("key", "format", "expected a lower-case key");
        } else if (!keys.add(key)) {
            reader.report("key", "duplicate", "keys must be unique within a screen");
        }
        return key;
    }

    private Button button(MapReader reader, Map<?, ?> fields) {
        String text = text(reader, fields, "text");
        return new Button(text, reader.text("hover-text", text, 512), actions(reader, fields, "click"));
    }

    private Identifier variable(MapReader reader, Map<?, ?> fields, VariableType type) {
        required(reader, fields, "var");
        String path = reader.path("var");
        var parsed = Identifier.parse(path, reader.text("var", null, 200));
        problems.addAll(parsed.problems());
        if (!parsed.isAccepted()) {
            return null;
        }
        Identifier key = parsed.orThrow();
        checkVariable(path, key, type);
        return key;
    }

    private void checkVariable(String path, Identifier key, VariableType type) {
        if (references == null) {
            return;
        }
        VariableDefinition definition = references.variables().get(key);
        if (definition == null) {
            problems.add(new Problem(path, "unknown-variable", key + " is not declared in variables.yml"));
        } else if (definition.type() != type) {
            problems.add(new Problem(path, "type", key + " must be a " + type.key() + " variable"));
        }
    }

    private Operand operand(String path, Object raw) {
        var parsed = LogicParser.operand(path, raw);
        problems.addAll(parsed.problems());
        if (!parsed.isAccepted()) {
            return null;
        }
        Operand value = parsed.orThrow();
        switch (value) {
            case Operand.Variable variable -> checkVariable(path + ".var", variable.key(), VariableType.NUMBER);
            case Operand.Data data when Facts.DATA.get(data.name()) != VariableType.NUMBER ->
                    problems.add(new Problem(path + ".data", "type", "expected numeric data"));
            case Operand.Literal literal when literal.value().type() != VariableType.NUMBER ->
                    problems.add(new Problem(path, "type", "expected a numeric operand"));
            default -> {
            }
        }
        return value;
    }

    private WidgetMath.Range range(MapReader reader, Map<?, ?> fields) {
        double min = number(reader, fields, "min", -Double.MAX_VALUE, Double.MAX_VALUE);
        double max = number(reader, fields, "max", -Double.MAX_VALUE, Double.MAX_VALUE);
        if (min >= max || !Double.isFinite(max - min)) {
            reader.report("max", "range", "max must exceed min with a finite span");
        }
        return new WidgetMath.Range(min, max);
    }

    private Condition condition(String path, Object raw) {
        if (raw == null) {
            return null;
        }
        Result<Condition> result = LogicParser.condition(path, raw);
        problems.addAll(result.problems());
        if (!result.isAccepted()) {
            return null;
        }
        Condition condition = result.orThrow();
        references(path, List.of(condition), List.of());
        return condition;
    }

    private List<Action> actions(MapReader reader, Map<?, ?> fields, String key) {
        String path = reader.path(key);
        var parsed = LogicParser.actions(path, fields.get(key));
        problems.addAll(parsed.problems());
        if (!parsed.isAccepted()) {
            return List.of();
        }
        List<Action> chain = parsed.orThrow();
        effects(path, chain);
        references(path, List.of(), chain);
        return chain;
    }

    private void references(String path, List<Condition> conditions, List<Action> chain) {
        if (references != null) {
            problems.addAll(MenuCatalog.checkReferences(path, conditions, chain, references.variables(),
                    references.menus(), references.materialExists(), references.commands(), references.currencies()));
        }
    }

    private void effects(String path, List<Action> chain) {
        for (int i = 0; i < chain.size(); i++) {
            String at = path + "[" + i + "]";
            switch (chain.get(i)) {
                case Action.If branch -> {
                    effects(at + ".if.then", branch.then());
                    effects(at + ".if.else", branch.otherwise());
                }
                case Action.Emit emit -> effect(at, emit);
                default -> {
                }
            }
        }
    }

    private void effect(String at, Action.Emit emit) {
        Map<String, String> args = emit.arguments();
        String path = at + ".emit";
        MapReader reader = section(path, args);
        String type = emit.type();
        if (type.startsWith("tab:")) {
            reader.rejectUnknownKeys(Set.of());
            target(reader, Map.of("type", type.substring(4)), "type", "tab");
            problems.addAll(reader.problems());
            return;
        }
        switch (type) {
            case "tab" -> {
                reader.rejectUnknownKeys(Set.of("id"));
                target(reader, args, "id", "tab");
            }
            case "next-tab", "previous-tab" -> {
                reader.rejectUnknownKeys(Set.of());
                if (tabIds.isEmpty()) {
                    reader.report("type", "unknown-tab", "this screen has no tabs");
                }
            }
            case "scroll" -> {
                reader.rejectUnknownKeys(Set.of("list", "by"));
                target(reader, args, "list", "list");
                if (!Set.of("-1", "1").contains(args.getOrDefault("by", ""))) {
                    reader.report("by", "range", "expected -1 or 1");
                }
            }
            case "modal" -> {
                reader.rejectUnknownKeys(Set.of("open", "close"));
                if (args.containsKey("open") == args.containsKey("close")) {
                    reader.report("type", "arguments", "expected exactly one of open or close");
                }
                if (args.containsKey("open")) {
                    target(reader, args, "open", "modal");
                }
                if (args.containsKey("close") && !"true".equals(args.get("close"))) {
                    target(reader, args, "close", "modal");
                }
            }
            default -> MenuEffect.validate("action", List.of(emit), SHARED_EFFECTS).forEach(problem ->
                    problems.add(new Problem(at + problem.path().substring("action[0]".length()),
                            problem.code(), problem.detail())));
        }
        problems.addAll(reader.problems());
    }

    private void target(MapReader reader, Map<String, String> args, String field, String type) {
        String key = args.getOrDefault(field, "");
        if (!key.matches("[a-z0-9_.-]{1,64}")) {
            reader.report(field, "format", "expected a lower-case " + type + " key");
        } else {
            targets.add(new EffectTarget(reader.path(field), key, type));
        }
    }

    private static MapReader section(String path, Map<?, ?> raw) {
        return MapReader.root(Map.of(path, raw)).section(path);
    }

    private static String text(MapReader reader, Map<?, ?> fields, String key) {
        required(reader, fields, key);
        return reader.text(key, "", 512);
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
