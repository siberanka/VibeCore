package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.logic.LogicReferences;
import com.siberanka.vibecore.menu.HeadSpec;
import com.siberanka.vibecore.pack.QrCode;
import com.siberanka.vibecore.project.DefinitionFiles;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.project.MigrationChain;
import com.siberanka.vibecore.variable.VariableDefinition;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;

/**
 * Hologram designs from {@code holograms/}, validated against the declared
 * variables.
 *
 * <pre>
 * schema-version: 1
 * billboard: center          # center, vertical, horizontal or fixed
 * view-range: 24             # blocks, 4 to 64
 * scale: 1.0                 # 0.25 to 4
 * shadow: true
 * background: "#40000000"    # ARGB, or omit for the default
 * visible: {compare: ...}    # optional per-viewer condition
 * animation: {preset: float}  # optional, see AnimationParser (presets or keyframes)
 * slides:
 *   - seconds: 5
 *     lines: ["&lt;gold&gt;Welcome, &lt;player&gt;", "&lt;gray&gt;Online: &lt;data:online&gt;"]
 *   - seconds: 5
 *     lines: ["&lt;aqua&gt;Clicks: &lt;var:example/clicks&gt;"]
 * </pre>
 *
 * <p>A line is text or one of {@code item}, {@code block}, {@code head} (a player head item), {@code face} (the
 * face of a skin in coloured cells), {@code image} (a PNG or animated GIF of {@code assets/images/}) and
 * {@code qr}. A slide may instead list {@code elements} of a free canvas, each with the same content and
 * {@code offset}, {@code anchor}, {@code rotation}, {@code scale}, {@code billboard} and {@code layer}. See
 * {@code docs/HOLOGRAMS.md}.
 */
public record HologramCatalog(Map<Identifier, HologramDesign> designs) {

    public static final MigrationChain SCHEMA = MigrationChain.of(1, List.of());
    private static final int MAX_SLIDES = 16;
    private static final int MAX_LINES = 16;
    private static final int MAX_TEXT = 256;
    private static final int MAX_ELEMENTS = 32;
    /** Pictures of one design: animated ones each send a change per frame and viewer. */
    private static final int MAX_PICTURES = 8;
    private static final Set<String> KINDS = Set.of("item", "block", "head", "face", "image", "qr");
    private static final Set<String> PLACEMENT = Set.of("offset", "anchor", "rotation", "scale", "billboard",
            "layer");

    public HologramCatalog {
        designs = Map.copyOf(designs);
    }

    public Optional<HologramDesign> design(Identifier id) {
        return Optional.ofNullable(designs.get(id));
    }

    public static Result<HologramCatalog> load(Path dataFolder, Map<Identifier, VariableDefinition> variables) {
        return load(dataFolder, variables, Set.<String>of());
    }

    public static Result<HologramCatalog> load(Path dataFolder, Map<Identifier, VariableDefinition> variables,
                                               Set<String> currencies) {
        return load(dataFolder, variables, currencies, key -> {
            Material material = Material.matchMaterial(key);
            return material != null && !material.isLegacy() && material.isItem() && !material.isAir();
        }, data -> {
            Bukkit.createBlockData(data);
            return true;
        });
    }

    static Result<HologramCatalog> load(Path dataFolder, Map<Identifier, VariableDefinition> variables,
                                        Predicate<String> itemMaterial, Predicate<String> blockData) {
        return load(dataFolder, variables, Set.of(), itemMaterial, blockData);
    }

    static Result<HologramCatalog> load(Path dataFolder, Map<Identifier, VariableDefinition> variables,
                                        Set<String> currencies, Predicate<String> itemMaterial,
                                        Predicate<String> blockData) {
        List<Problem> problems = new ArrayList<>();
        Map<Identifier, HologramDesign> designs = new TreeMap<>();
        Set<Identifier> used = new HashSet<>();
        for (var entry : DefinitionFiles.read(dataFolder.resolve("holograms"), "holograms", problems).entrySet()) {
            List<Problem> found = new ArrayList<>();
            HologramDesign design = design(entry.getKey(), entry.getValue(), found, used, itemMaterial, blockData,
                    dataFolder.resolve("assets").resolve("images"));
            if (design != null) {
                Set<String> traded = new HashSet<>();
                LogicReferences.currencies(design.visible(), traded);
                traded.stream().filter(id -> !id.equals(ShopCurrency.DEFAULT_ID) && !currencies.contains(id)).sorted()
                        .forEach(id -> found.add(new Problem("visible", "unknown-currency",
                                id + " is not declared in config.yml")));
            }
            problems.addAll(DefinitionFiles.label("holograms", entry.getKey(), found));
            if (design != null) {
                designs.put(entry.getKey(), design);
            }
        }
        used.stream().filter(key -> !variables.containsKey(key)).sorted().forEach(key -> problems.add(
                new Problem("holograms", "unknown-variable", key + " is not declared in variables.yml")));
        return problems.isEmpty() ? Result.accepted(new HologramCatalog(designs)) : Result.rejected(problems);
    }

    private static HologramDesign design(Identifier id, Map<String, Object> raw, List<Problem> problems,
                                         Set<Identifier> used, Predicate<String> itemMaterial, Predicate<String> blockData,
                                         Path images) {
        Result<Map<String, Object>> migrated = SCHEMA.migrate(raw);
        problems.addAll(migrated.problems());
        if (!migrated.isAccepted()) {
            return null;
        }
        Map<String, Object> document = migrated.orThrow();
        MapReader reader = MapReader.root(document);
        reader.rejectUnknownKeys(Set.of(MigrationChain.VERSION_KEY, "billboard", "view-range", "scale", "shadow",
                "background", "visible", "slides", "animation"));
        String billboardKey = reader.text("billboard", "center", 16);
        HologramDesign.Billboard billboard = null;
        try {
            billboard = HologramDesign.Billboard.valueOf(billboardKey.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            reader.report("billboard", "format", "use center, vertical, horizontal or fixed");
        }
        double range = reader.number("view-range", 24, 4, 64);
        double scale = reader.number("scale", 1, 0.25, 4);
        boolean shadow = reader.bool("shadow", false);
        Integer background = null;
        String backgroundText = reader.text("background", 16).orElse(null);
        if (backgroundText != null) {
            if (backgroundText.matches("#[0-9a-fA-F]{8}")) {
                background = (int) Long.parseLong(backgroundText.substring(1), 16);
            } else {
                reader.report("background", "format", "expected an ARGB colour such as #40000000");
            }
        }
        Condition visible = null;
        if (document.get("visible") != null) {
            Result<Condition> parsed = LogicParser.condition("visible", document.get("visible"));
            problems.addAll(parsed.problems());
            visible = parsed.isAccepted() ? parsed.orThrow() : null;
            LogicReferences.collect(visible, used, new HashSet<>());
        }
        Animation animation = document.get("animation") == null ? null
                : AnimationParser.parse("animation", document.get("animation"), problems);
        Checks checks = new Checks(problems, used, itemMaterial, blockData, images);
        List<HologramDesign.Slide> slides = slides(document.get("slides"), checks,
                billboard == null ? HologramDesign.Billboard.CENTER : billboard);
        problems.addAll(reader.problems());
        if (!problems.isEmpty()) {
            return null;
        }
        return new HologramDesign(id, slides, billboard, range, (float) scale, shadow, background, visible,
                animation);
    }

    /** What parsing one design needs. */
    private record Checks(List<Problem> problems, Set<Identifier> used, Predicate<String> itemMaterial,
                          Predicate<String> blockData, Path images) {
    }

    private static List<HologramDesign.Slide> slides(Object raw, Checks checks,
                                                     HologramDesign.Billboard billboard) {
        List<Problem> problems = checks.problems();
        if (!(raw instanceof List<?> list) || list.isEmpty() || list.size() > MAX_SLIDES) {
            problems.add(new Problem("slides", "type", "expected 1 to " + MAX_SLIDES + " slides"));
            return List.of();
        }
        List<HologramDesign.Slide> slides = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            String path = "slides[" + index + "]";
            if (!(list.get(index) instanceof Map<?, ?> section)) {
                problems.add(new Problem(path, "type", "expected a slide section"));
                continue;
            }
            Map<String, Object> copy = copy(section);
            MapReader reader = MapReader.root(copy);
            reader.rejectUnknownKeys(Set.of("seconds", "lines", "elements"));
            double seconds = reader.number("seconds", 5, 0.5, 3600);
            List<HologramDesign.Line> lines = new ArrayList<>();
            List<HologramDesign.Element> elements = new ArrayList<>();
            if (copy.containsKey("lines") == copy.containsKey("elements")) {
                problems.add(new Problem(path, "source", "set either lines or elements"));
            } else if (copy.containsKey("elements")) {
                if (!(copy.get("elements") instanceof List<?> raws) || raws.isEmpty() || raws.size() > MAX_ELEMENTS) {
                    problems.add(new Problem(path + ".elements", "type",
                            "expected 1 to " + MAX_ELEMENTS + " elements"));
                } else {
                    for (int i = 0; i < raws.size(); i++) {
                        var element = element(path + ".elements[" + i + "]", raws.get(i), checks, billboard);
                        if (element != null) {
                            elements.add(element);
                        }
                    }
                }
            } else if (!(copy.get("lines") instanceof List<?> rawLines) || rawLines.isEmpty()
                    || rawLines.size() > MAX_LINES) {
                problems.add(new Problem(path + ".lines", "type", "expected 1 to " + MAX_LINES + " lines"));
            } else {
                for (int i = 0; i < rawLines.size(); i++) {
                    var line = line(path + ".lines[" + i + "]", rawLines.get(i), checks);
                    if (line != null) {
                        lines.add(line);
                    }
                }
            }
            long pictures = java.util.stream.Stream.concat(lines.stream(),
                            elements.stream().map(HologramDesign.Element::content))
                    .filter(HologramDesign.Picture.class::isInstance).count();
            if (pictures > MAX_PICTURES) {
                problems.add(new Problem(path, "size-limit", "at most " + MAX_PICTURES + " pictures on a slide"));
            }
            reader.problems().forEach(problem ->
                    problems.add(new Problem(path + "." + problem.path(), problem.code(), problem.detail())));
            slides.add(new HologramDesign.Slide(lines, elements, Math.round(seconds * 1000)));
        }
        return slides;
    }

    private static Map<String, Object> copy(Map<?, ?> section) {
        Map<String, Object> copy = new java.util.LinkedHashMap<>();
        section.forEach((key, value) -> copy.put(String.valueOf(key), value));
        return copy;
    }

    private static HologramDesign.Element element(String path, Object raw, Checks checks,
                                                  HologramDesign.Billboard billboard) {
        if (!(raw instanceof Map<?, ?> section)) {
            checks.problems().add(new Problem(path, "type", "expected an element such as {text: Hello}"));
            return null;
        }
        Map<String, Object> content = copy(section);
        Map<String, Object> placement = new java.util.LinkedHashMap<>();
        PLACEMENT.forEach(key -> {
            if (content.containsKey(key)) {
                placement.put(key, content.remove(key));
            }
        });
        HologramDesign.Line line = content.size() == 1 && content.get("text") instanceof String text
                ? line(path + ".text", text, checks)
                : line(path, content, checks);
        MapReader reader = MapReader.root(placement);
        float scale = (float) reader.number("scale", 1, 0.05, 8);
        int layer = reader.integer("layer", 0, 0, 32);
        float[] offset = triple(reader, placement, "offset", 16);
        float[] rotation = triple(reader, placement, "rotation", 360);
        HologramDesign.Anchor anchor = choice(reader, "anchor", HologramDesign.Anchor.CENTER,
                HologramDesign.Anchor.class);
        HologramDesign.Billboard turns = choice(reader, "billboard", billboard, HologramDesign.Billboard.class);
        if (line instanceof HologramDesign.Text && anchor.horizontal() != 0) {
            reader.report("anchor", "format", "text is centred; use center, top or bottom");
        }
        reader.problems().forEach(problem ->
                checks.problems().add(new Problem(path + "." + problem.path(), problem.code(), problem.detail())));
        return line == null ? null : new HologramDesign.Element(line, offset[0], offset[1], offset[2], anchor,
                rotation[0], rotation[1], rotation[2], scale, turns, layer);
    }

    private static <E extends Enum<E>> E choice(MapReader reader, String key, E fallback, Class<E> type) {
        String text = reader.text(key, "", 16);
        if (text.isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, text.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException unknown) {
            reader.report(key, "format", "use one of " + java.util.Arrays.stream(type.getEnumConstants())
                    .map(value -> value.name().toLowerCase(Locale.ROOT).replace('_', '-')).toList());
            return fallback;
        }
    }

    private static float[] triple(MapReader reader, Map<String, Object> map, String key, double limit) {
        float[] out = new float[3];
        Object raw = map.get(key);
        if (raw == null) {
            return out;
        }
        if (raw instanceof List<?> list && list.size() == 3 && list.stream().allMatch(value ->
                value instanceof Number number && Math.abs(number.doubleValue()) <= limit)) {
            for (int i = 0; i < 3; i++) {
                out[i] = ((Number) list.get(i)).floatValue();
            }
        } else {
            reader.report(key, "format", "expected three numbers from -" + (int) limit + " to " + (int) limit);
        }
        return out;
    }

    private static HologramDesign.Line line(String path, Object raw, Checks checks) {
        List<Problem> problems = checks.problems();
        if (raw instanceof String text && text.length() <= MAX_TEXT) {
            variables(text, checks.used());
            return new HologramDesign.Text(text);
        }
        if (!(raw instanceof Map<?, ?> section) || section.size() != 1
                || !KINDS.contains(String.valueOf(section.keySet().iterator().next()))) {
            problems.add(new Problem(path, "type",
                    "expected text of at most 256 characters, item, block, head, face, image or qr"));
            return null;
        }
        String kind = String.valueOf(section.keySet().iterator().next());
        if (!(section.get(kind) instanceof Map<?, ?> fields)) {
            problems.add(new Problem(path + "." + kind, "type", "expected a " + kind + " section"));
            return null;
        }
        MapReader reader = MapReader.root(Map.of(path + "." + kind, fields)).section(path + "." + kind);
        HologramDesign.Line line = switch (kind) {
            case "item" -> item(reader, fields, checks);
            case "block" -> block(reader, checks);
            case "head" -> {
                reader.rejectUnknownKeys(Set.of("skin", "scale", "spin"));
                String skin = skin(reader, false);
                yield new HologramDesign.Head(skin, (float) reader.number("scale", 1, 0.05, 4),
                        (float) reader.number("spin", 0, -720, 720));
            }
            case "face" -> {
                reader.rejectUnknownKeys(Set.of("skin", "hat", "scale"));
                String skin = skin(reader, true);
                yield new HologramDesign.Face(skin, reader.bool("hat", true),
                        (float) reader.number("scale", 0.5, 0.05, 4));
            }
            case "image" -> image(reader, checks);
            default -> qr(reader);
        };
        problems.addAll(reader.problems());
        return line;
    }

    private static HologramDesign.Line item(MapReader reader, Map<?, ?> fields, Checks checks) {
        reader.rejectUnknownKeys(Set.of("material", "scale", "custom-model-data", "item-model", "spin",
                "display"));
        float scale = (float) reader.number("scale", 0.5, 0.05, 4);
        String key = reader.text("material", "", 128);
        if (key.isBlank() || !checks.itemMaterial().test(key)) {
            reader.report("material", "material", "expected a valid item material");
        }
        Integer cmd = fields.containsKey("custom-model-data")
                ? reader.integer("custom-model-data", 0, 0, Integer.MAX_VALUE) : null;
        String modelText = reader.text("item-model", null, 128);
        var model = modelText == null ? null : NamespacedKey.fromString(modelText);
        if (modelText != null && (model == null || !modelText.contains(":"))) {
            reader.report("item-model", "format", "expected a namespaced item model key");
        }
        float spin = (float) reader.number("spin", 0, -720, 720);
        String display = reader.text("display", "none", 16).toUpperCase(Locale.ROOT);
        if (!Set.of("NONE", "GUI", "GROUND", "FIXED", "HEAD").contains(display)) {
            reader.report("display", "format", "use none, gui, ground, fixed or head");
        }
        return new HologramDesign.Item(key, cmd, model, scale, spin, display);
    }

    private static HologramDesign.Line block(MapReader reader, Checks checks) {
        reader.rejectUnknownKeys(Set.of("data", "scale"));
        float scale = (float) reader.number("scale", 0.5, 0.05, 4);
        String data = reader.text("data", "", 256);
        boolean valid;
        try {
            valid = !data.isBlank() && checks.blockData().test(data);
        } catch (IllegalArgumentException invalid) {
            valid = false;
        }
        if (!valid) {
            reader.report("data", "block-data", "expected a valid block and properties");
        }
        return new HologramDesign.Block(data, scale);
    }

    /** viewer, a player UUID, an official texture value and, for faces, a skin file of assets/images/. */
    private static String skin(MapReader reader, boolean files) {
        String skin = reader.text("skin", "viewer", 4096);
        boolean valid = skin.equals(HeadSpec.VIEWER) || HeadSpec.uuid(skin) != null
                || HeadSpec.textureUrl(skin) != null
                || files && skin.matches("file:[A-Za-z0-9_-][A-Za-z0-9_./-]{0,96}\\.png") && !skin.contains("..");
        if (!valid) {
            reader.report("skin", "format", "use viewer, a player UUID, a texture value of textures.minecraft.net"
                    + (files ? " or file:<skin.png>" : ""));
        }
        return skin;
    }

    private static HologramDesign.Line image(MapReader reader, Checks checks) {
        reader.rejectUnknownKeys(Set.of("file", "width", "scale"));
        String file = reader.text("file", "", 128);
        int width = reader.integer("width", 0, 0, HologramArt.MAX_SIZE);
        float scale = (float) reader.number("scale", 1, 0.05, 8);
        var art = HologramArt.image(checks.images(), file, width, "file");
        if (!art.isAccepted()) {
            art.problems().forEach(problem -> reader.report("file", problem.code(), problem.detail()));
            return null;
        }
        var loaded = art.orThrow();
        return new HologramDesign.Picture(loaded.glyphs(), loaded.millis(), loaded.width(), loaded.height(), scale,
                file);
    }

    private static HologramDesign.Line qr(MapReader reader) {
        reader.rejectUnknownKeys(Set.of("text", "module-pixels", "scale"));
        String text = reader.text("text", "", QrCode.MAX_BYTES);
        int pixels = reader.integer("module-pixels", 2, 1, 4);
        float scale = (float) reader.number("scale", 1, 0.05, 8);
        if (!QrCode.fits(text)) {
            reader.report("text", "size", "expected 1 to " + QrCode.MAX_BYTES + " bytes of text");
            return null;
        }
        var art = HologramArt.qr(text, pixels);
        return new HologramDesign.Picture(art.glyphs(), art.millis(), art.width(), art.height(), scale, text);
    }

    /** Records {@code <var:key>} references of a text line for validation. */
    private static void variables(String text, Set<Identifier> used) {
        var matcher = java.util.regex.Pattern.compile("<var:([a-z0-9_.:/-]+)>").matcher(text);
        while (matcher.find()) {
            Identifier.parse("var", matcher.group(1)).map(used::add);
        }
    }
}
