package com.siberanka.vibecore.hud;

import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.logic.LogicReferences;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.pack.PixelColor;
import com.siberanka.vibecore.project.Identifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Reads the {@code elements} section of a HUD file. */
public final class HudElementParser {

    public static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,24}");
    private static final Set<String> COMMON = Set.of("type", "anchor", "x", "y", "when", "hidden", "animation");
    private static final Set<String> BAR = Set.of("source", "value", "max", "style", "segments", "fill", "empty",
            "border", "reverse", "hide-full", "creative");
    private static final Set<String> IMAGE = Set.of("image", "frames", "height");

    private HudElementParser() {
    }

    /** Elements in file order, which is the drawing order; invalid ones are left out and reported. */
    public static List<HudElement> parse(Object raw, List<Problem> problems, Set<Identifier> variables,
                                         Set<String> materials) {
        List<HudElement> elements = new ArrayList<>();
        if (raw == null) {
            return elements;
        }
        if (!(raw instanceof Map<?, ?> map) || map.size() > HudElement.MAX_ELEMENTS) {
            problems.add(new Problem("elements", "format",
                    "expected at most " + HudElement.MAX_ELEMENTS + " named elements"));
            return elements;
        }
        for (var entry : map.entrySet()) {
            String name = String.valueOf(entry.getKey());
            String path = "elements." + name;
            if (!NAME.matcher(name).matches() || !(entry.getValue() instanceof Map<?, ?> fields)) {
                problems.add(new Problem(path, "format", "expected a name of [a-z0-9_]{1,24} with settings"));
                continue;
            }
            int before = problems.size();
            HudElement element = element(name, path, fields, problems, variables, materials);
            if (element != null && problems.size() == before) {
                elements.add(element);
            }
        }
        return elements;
    }

    private static HudElement element(String name, String path, Map<?, ?> raw, List<Problem> problems,
                                      Set<Identifier> variables, Set<String> materials) {
        Map<String, Object> fields = new java.util.LinkedHashMap<>();
        raw.forEach((key, value) -> fields.put(String.valueOf(key), value));
        MapReader reader = MapReader.root(fields);
        HudElement.Kind kind = choice(HudElement.Kind.class, reader.text("type", "", 16), path + ".type", problems);
        if (kind == null) {
            return null;
        }
        for (String key : fields.keySet()) {
            boolean known = COMMON.contains(key) || switch (kind) {
                case BAR -> BAR.contains(key);
                case TEXT -> key.equals("text");
                case IMAGE -> IMAGE.contains(key);
            };
            if (!known) {
                problems.add(new Problem(path + "." + key, "unknown-key", "unknown setting"));
            }
        }
        HudElement.Anchor anchor = HudElement.Anchor.of(reader.text("anchor", "top-left", 16));
        if (anchor == null) {
            problems.add(new Problem(path + ".anchor", "format",
                    "use top-left, top, top-right, left, center, right, bottom-left, bottom or bottom-right"));
        }
        int x = reader.integer("x", 0, -HudElement.MAX_OFFSET, HudElement.MAX_OFFSET);
        int y = reader.integer("y", 0, -HudElement.MAX_OFFSET, HudElement.MAX_OFFSET);
        boolean hidden = reader.bool("hidden", false);
        Condition when = null;
        if (fields.get("when") != null) {
            Result<Condition> parsed = LogicParser.condition(path + ".when", fields.get("when"));
            problems.addAll(parsed.problems());
            when = parsed.isAccepted() ? parsed.orThrow() : null;
            LogicReferences.collect(when, variables, materials);
        }
        HudElement.Bar bar = null;
        String text = null;
        String image = null;
        int frames = 1;
        int height = 0;
        switch (kind) {
            case BAR -> bar = bar(path, fields, reader, problems, variables);
            case TEXT -> {
                text = reader.text("text", "", 256);
                if (text.isEmpty()) {
                    problems.add(new Problem(path + ".text", "missing", "a text element needs text"));
                }
            }
            case IMAGE -> {
                image = reader.text("image", "", 128);
                frames = reader.integer("frames", 1, 1, 32);
                height = reader.integer("height", 0, 0, 128);
                if (!image.endsWith(".png")) {
                    problems.add(new Problem(path + ".image", "missing", "expected a .png file in assets/images/"));
                }
            }
        }
        HudElement.Animation animation = animation(path + ".animation", fields.get("animation"), problems);
        if (animation != null && animation.motion() == HudElement.Motion.FRAMES && frames < 2) {
            problems.add(new Problem(path + ".animation.type", "format", "frames needs an image with frames"));
        }
        reader.problems().forEach(problem ->
                problems.add(new Problem(path + "." + problem.path(), problem.code(), problem.detail())));
        return anchor == null ? null : new HudElement(name, kind, anchor, x, y, when, hidden, bar, text, image,
                frames, height, animation);
    }

    private static HudElement.Bar bar(String path, Map<String, Object> fields, MapReader reader,
                                      List<Problem> problems, Set<Identifier> variables) {
        HudElement.Source source = choice(HudElement.Source.class, reader.text("source", "custom", 16),
                path + ".source", problems);
        HudElement.Style style = choice(HudElement.Style.class, reader.text("style", "icons", 16),
                path + ".style", problems);
        if (source == null || style == null) {
            return null;
        }
        Object value = fields.get("value");
        Object max = fields.get("max");
        switch (source) {
            case HEALTH -> {
                value = value == null ? Map.of("data", "health") : value;
                max = max == null ? Map.of("data", "max-health") : max;
            }
            case FOOD -> {
                value = value == null ? Map.of("data", "food") : value;
                max = max == null ? 20 : max;
            }
            case ARMOR -> {
                value = value == null ? Map.of("data", "armor") : value;
                max = max == null ? 20 : max;
            }
            case AIR -> {
                value = value == null ? Map.of("data", "air") : value;
                max = max == null ? 300 : max;
            }
            case XP -> {
                value = value == null ? Map.of("data", "exp") : value;
                max = max == null ? 1 : max;
            }
            case CUSTOM -> {
                if (value == null || max == null) {
                    problems.add(new Problem(path, "missing", "a custom bar needs value and max"));
                    return null;
                }
            }
        }
        int segments = reader.integer("segments", style == HudElement.Style.SMOOTH ? 40 : 10, 1, 50);
        String fill = switch (source) {
            case HEALTH -> "#e0393e";
            case FOOD -> "#c98a3b";
            case ARMOR -> "#c9d1d9";
            case AIR -> "#6ec6ff";
            case XP, CUSTOM -> "#80ff20";
        };
        return new HudElement.Bar(source, operand(path + ".value", value, problems, variables),
                operand(path + ".max", max, problems, variables), style, segments,
                color(reader, "fill", fill, path, problems), color(reader, "empty", "#3a3a3a", path, problems),
                color(reader, "border", "#101010", path, problems), reader.bool("reverse", false),
                reader.bool("hide-full", source == HudElement.Source.AIR), reader.bool("creative", false));
    }

    private static Operand operand(String path, Object raw, List<Problem> problems, Set<Identifier> variables) {
        Result<Operand> parsed = LogicParser.operand(path, raw);
        problems.addAll(parsed.problems());
        if (!parsed.isAccepted()) {
            return null;
        }
        LogicReferences.collect(parsed.orThrow(), variables);
        return parsed.orThrow();
    }

    private static HudElement.Animation animation(String path, Object raw, List<Problem> problems) {
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof Map<?, ?> map) || !Set.of("type", "period", "distance", "play").containsAll(
                map.keySet())) {
            problems.add(new Problem(path, "format", "expected {type: blink, period: 10}"));
            return null;
        }
        Map<String, Object> fields = new java.util.LinkedHashMap<>();
        map.forEach((key, value) -> fields.put(String.valueOf(key), value));
        MapReader reader = MapReader.root(fields);
        HudElement.Motion motion = choice(HudElement.Motion.class, reader.text("type", "", 16), path + ".type",
                problems);
        int period = reader.integer("period", 10, 2, 200);
        int distance = reader.integer("distance", 4, 1, 40);
        boolean play = reader.bool("play", true);
        reader.problems().forEach(problem ->
                problems.add(new Problem(path + "." + problem.path(), problem.code(), problem.detail())));
        return motion == null ? null : new HudElement.Animation(motion, period, distance, play);
    }

    private static int color(MapReader reader, String key, String fallback, String path, List<Problem> problems) {
        var parsed = PixelColor.parse(reader.text(key, fallback, 16));
        if (parsed.isEmpty()) {
            problems.add(new Problem(path + "." + key, "format", "expected a colour such as \"#e0393e\""));
        }
        return parsed.orElse(0);
    }

    private static <E extends Enum<E>> E choice(Class<E> type, String raw, String path, List<Problem> problems) {
        for (E value : type.getEnumConstants()) {
            if (value.name().toLowerCase(Locale.ROOT).equals(raw)) {
                return value;
            }
        }
        problems.add(new Problem(path, "format", "use one of " + java.util.Arrays.stream(type.getEnumConstants())
                .map(value -> value.name().toLowerCase(Locale.ROOT)).toList()));
        return null;
    }
}
