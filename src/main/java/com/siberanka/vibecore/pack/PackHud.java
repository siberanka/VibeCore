package com.siberanka.vibecore.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.hud.HudArt;
import com.siberanka.vibecore.hud.HudElement;
import com.siberanka.vibecore.hud.HudElementParser;
import com.siberanka.vibecore.hud.HudLayout;
import com.siberanka.vibecore.project.Identifier;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The HUD part of the pack: the {@code hud} settings of {@code assets/pack.yml}
 * and the pictures and fonts that the elements of {@code huds/} need.
 *
 * <pre>
 * hud:
 *   anchoring: shader            # or fixed: no shader, positions assume the screen below
 *   assumed-screen: {width: 480, height: 270}
 *   carrier-color: white         # boss bar colour made invisible to carry the elements
 *   hide-vanilla: [health, food, armor, air, experience]
 *   crosshair: vanilla           # none, dot, cross, circle or {image: aim.png}
 * </pre>
 *
 * @param glyphs      element pictures, added to the pack's glyph font
 * @param textAscents heights at which element text is written
 * @param hidden      vanilla parts replaced with nothing
 * @param crosshair   replacement for the vanilla crosshair, or null
 */
public record PackHud(HudLayout.Screen screen, String carrier, Set<String> hidden, AssetImage crosshair,
                      Map<String, PackSource.Glyph> glyphs, Set<Integer> textAscents, boolean elements) {

    private static final Set<String> PARTS = Set.of("health", "food", "armor", "air", "experience");
    private static final Set<String> COLORS = Set.of("pink", "blue", "red", "green", "yellow", "purple", "white");
    private static final int DEFAULT_WIDTH = 480;
    private static final int DEFAULT_HEIGHT = 270;

    public PackHud {
        hidden = Set.copyOf(hidden);
        glyphs = Map.copyOf(glyphs);
        textAscents = Set.copyOf(textAscents);
    }

    static PackHud empty() {
        return new PackHud(new HudLayout.Screen(true, DEFAULT_WIDTH, DEFAULT_HEIGHT), "white", Set.of(), null,
                Map.of(), Set.of(), false);
    }

    /** Whether the pack changes anything for the HUD. */
    boolean unused() {
        return !elements && hidden.isEmpty() && crosshair == null;
    }

    /**
     * Reads the settings and draws the elements. HUD files with mistakes are
     * the HUD module's to report; their valid elements are still drawn.
     */
    static PackHud load(Path dataFolder, Object raw, List<Problem> problems) {
        String path = "assets/pack.yml: hud";
        Map<String, Object> settings = new java.util.LinkedHashMap<>();
        if (raw instanceof Map<?, ?> map) {
            map.forEach((key, value) -> settings.put(String.valueOf(key), value));
        } else if (raw != null) {
            problems.add(new Problem(path, "format", "expected a section"));
        }
        MapReader reader = MapReader.root(settings);
        reader.rejectUnknownKeys(Set.of("anchoring", "assumed-screen", "carrier-color", "hide-vanilla",
                "crosshair"));
        String anchoring = reader.text("anchoring", "shader", 16);
        if (!anchoring.equals("shader") && !anchoring.equals("fixed")) {
            problems.add(new Problem(path + ".anchoring", "format", "use shader or fixed"));
        }
        MapReader assumed = reader.section("assumed-screen");
        assumed.rejectUnknownKeys(Set.of("width", "height"));
        HudLayout.Screen screen = new HudLayout.Screen(anchoring.equals("shader"),
                assumed.integer("width", DEFAULT_WIDTH, 320, 2000),
                assumed.integer("height", DEFAULT_HEIGHT, 240, 1200));
        String carrier = reader.text("carrier-color", "white", 16);
        if (!COLORS.contains(carrier)) {
            problems.add(new Problem(path + ".carrier-color", "format", "use one of " + new TreeSet<>(COLORS)));
        }
        Set<String> wanted = new TreeSet<>();
        if (settings.get("hide-vanilla") != null) {
            if (settings.get("hide-vanilla") instanceof List<?> list && PARTS.containsAll(list)) {
                list.forEach(part -> wanted.add((String) part));
            } else {
                problems.add(new Problem(path + ".hide-vanilla", "format", "a list of " + new TreeSet<>(PARTS)));
            }
        }
        AssetImage crosshair = crosshair(dataFolder, settings.get("crosshair"), path + ".crosshair", problems);
        reader.problems().forEach(problem ->
                problems.add(new Problem(path + "." + problem.path(), problem.code(), problem.detail())));

        Map<String, PackSource.Glyph> glyphs = new TreeMap<>();
        Set<Integer> texts = new TreeSet<>();
        Set<String> replaced = new HashSet<>();
        boolean any = false;
        var documents = com.siberanka.vibecore.project.DefinitionFiles.read(dataFolder.resolve("huds"), "huds",
                new ArrayList<>());
        for (var entry : documents.entrySet()) {
            for (HudElement element : HudElementParser.parse(entry.getValue().get("elements"), new ArrayList<>(),
                    new HashSet<>(), new HashSet<>())) {
                any = true;
                if (element.bar() != null) {
                    replaced.add(element.bar().source() == HudElement.Source.XP ? "experience"
                            : element.bar().source().name().toLowerCase(java.util.Locale.ROOT));
                }
                draw(dataFolder, entry.getKey(), element, screen, glyphs, texts, problems);
            }
        }
        // a vanilla part is only hidden while some bar shows the same value, so it is never just lost
        wanted.retainAll(replaced);
        return new PackHud(screen, carrier, wanted, crosshair, glyphs, texts, any);
    }

    private static AssetImage crosshair(Path dataFolder, Object raw, String path, List<Problem> problems) {
        if (raw == null || "vanilla".equals(raw)) {
            return null;
        }
        if (raw instanceof String style && Set.of("none", "dot", "cross", "circle").contains(style)) {
            return AssetImage.of(path, HudArt.crosshair(style)).orThrow();
        }
        if (raw instanceof Map<?, ?> map && map.keySet().equals(Set.of("image"))
                && map.get("image") instanceof String file) {
            Result<AssetImage> read = image(dataFolder, file, path, 15, 15);
            problems.addAll(read.problems());
            return read.isAccepted() ? read.orThrow() : null;
        }
        problems.add(new Problem(path, "format", "use vanilla, none, dot, cross, circle or {image: aim.png}"));
        return null;
    }

    private static Result<AssetImage> image(Path dataFolder, String name, String path, int width, int height) {
        try {
            Path file = AtomicFiles.resolveContained(dataFolder.resolve("assets").resolve("images"), name);
            if (!name.endsWith(".png") || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                    || Files.size(file) > AssetImage.MAX_BYTES) {
                return Result.rejected(path, "missing", name + " is not a usable .png file in assets/images/");
            }
            return AssetImage.read(path, Files.readAllBytes(file), width, height);
        } catch (IOException unsafe) {
            return Result.rejected(path, "path", "must be a plain file name below assets/images/");
        }
    }

    private static void draw(Path dataFolder, Identifier hud, HudElement element, HudLayout.Screen screen,
                             Map<String, PackSource.Glyph> glyphs, Set<Integer> texts, List<Problem> problems) {
        String path = "huds/" + hud.path() + ".yml: elements." + element.name();
        switch (element.kind()) {
            case BAR -> {
                int height = HudArt.cellHeight(element.bar().style());
                int ascent = HudLayout.ascent(element.anchor(), element.y(), height, screen);
                for (String cell : HudArt.CELLS) {
                    add(glyphs, HudLayout.glyph(hud, element.name(), cell),
                            AssetImage.of(path, HudArt.cell(element.bar(), cell)).orThrow(), height, ascent);
                }
            }
            case TEXT -> texts.add(HudLayout.ascent(element.anchor(), element.y(), 8, screen));
            case IMAGE -> {
                Result<AssetImage> read = image(dataFolder, element.image(), path + ".image", 256, 1024);
                problems.addAll(read.problems());
                if (!read.isAccepted()) {
                    return;
                }
                BufferedImage strip = read.orThrow().decode();
                int each = strip.getHeight() / element.frames();
                if (each < 1 || each > 256 || strip.getHeight() % element.frames() != 0) {
                    problems.add(new Problem(path + ".frames", "dimensions",
                            "the image height must be frames times at most 256"));
                    return;
                }
                int height = element.height() == 0 ? each : element.height();
                int ascent = HudLayout.ascent(element.anchor(), element.y(), height, screen);
                for (int frame = 0; frame < element.frames(); frame++) {
                    add(glyphs, HudLayout.glyph(hud, element.name(), Integer.toString(frame)),
                            AssetImage.of(path, strip.getSubimage(0, frame * each, strip.getWidth(), each)).orThrow(),
                            height, ascent);
                }
            }
        }
    }

    private static void add(Map<String, PackSource.Glyph> glyphs, String id, AssetImage image, int height,
                            int ascent) {
        glyphs.put(id, new PackSource.Glyph(id, image, height, ascent));
    }

    /** Width on screen and advance of a pack picture, as the client computes them. */
    static int[] metrics(PackSource.Glyph glyph) {
        float scale = (float) glyph.height() / glyph.image().height();
        return new int[] {Math.round(glyph.image().width() * scale),
                (int) (0.5 + glyph.image().visibleWidth() * scale) + 1};
    }

    /** The fonts, shader and replaced vanilla textures. */
    void write(Map<String, byte[]> files) {
        for (int ascent : textAscents) {
            files.put("assets/" + PackCompiler.NAMESPACE + "/font/" + HudLayout.textFont(ascent) + ".json",
                    textFont(ascent));
        }
        if (elements && screen.shader()) {
            files.put("assets/minecraft/shaders/core/rendertype_text.vsh", shader(hidden.contains("experience")));
        }
        if (elements) {
            blank(files, "boss_bar/" + carrier + "_background", 182, 5);
            blank(files, "boss_bar/" + carrier + "_progress", 182, 5);
        }
        for (String part : new TreeSet<>(hidden)) {
            switch (part) {
                case "health" -> hearts().forEach(name -> blank(files, "hud/heart/" + name, 9, 9));
                case "food" -> List.of("food_full", "food_half", "food_empty", "food_full_hunger",
                        "food_half_hunger", "food_empty_hunger").forEach(name -> blank(files, "hud/" + name, 9, 9));
                case "armor" -> List.of("armor_full", "armor_half", "armor_empty")
                        .forEach(name -> blank(files, "hud/" + name, 9, 9));
                case "air" -> List.of("air", "air_bursting", "air_empty")
                        .forEach(name -> blank(files, "hud/" + name, 9, 9));
                default -> List.of("experience_bar_background", "experience_bar_progress")
                        .forEach(name -> blank(files, "hud/" + name, 182, 5));
            }
        }
        if (crosshair != null) {
            files.put("assets/minecraft/textures/gui/sprites/hud/crosshair.png", crosshair.bytes());
        }
    }

    /** Every heart of the vanilla bar; the mount's hearts stay. */
    static List<String> hearts() {
        List<String> names = new ArrayList<>(List.of("container", "container_blinking", "container_hardcore",
                "container_hardcore_blinking"));
        for (String kind : List.of("", "poisoned_", "withered_", "absorbing_", "frozen_")) {
            for (String mode : List.of("", "hardcore_")) {
                for (String part : List.of("full", "half")) {
                    names.add(kind + mode + part);
                    names.add(kind + mode + part + "_blinking");
                }
            }
        }
        return names;
    }

    private static void blank(Map<String, byte[]> files, String sprite, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        files.put("assets/minecraft/textures/gui/sprites/" + sprite + ".png",
                AssetImage.of(sprite, image).orThrow().bytes());
    }

    private static byte[] textFont(int ascent) {
        JsonArray providers = new JsonArray();
        JsonObject space = new JsonObject();
        space.addProperty("type", "space");
        JsonObject advances = new JsonObject();
        advances.addProperty(" ", 4);
        space.add("advances", advances);
        providers.add(space);

        char[][] ascii = new char[16][16];
        for (char character = '!'; character < 127; character++) {
            ascii[character / 16][character % 16] = character;
        }
        providers.add(grid("minecraft:font/ascii.png", 8, ascent, ascii));
        // the Turkish letters, at their places in the vanilla accented picture, which sits 3 pixels higher
        char[][] accented = new char[75][16];
        String letters = "ÇÖÜçöüĞğİıŞş";
        int[][] cells = {{0, 7}, {1, 6}, {1, 10}, {2, 3}, {2, 13}, {3, 1}, {5, 4}, {5, 5}, {6, 6}, {6, 7},
                {9, 0}, {9, 1}};
        for (int index = 0; index < cells.length; index++) {
            accented[cells[index][0]][cells[index][1]] = letters.charAt(index);
        }
        providers.add(grid("minecraft:font/accented.png", 12, ascent + 3, accented));
        JsonObject font = new JsonObject();
        font.add("providers", providers);
        return (font + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static JsonObject grid(String file, int height, int ascent, char[][] cells) {
        JsonObject provider = new JsonObject();
        provider.addProperty("type", "bitmap");
        provider.addProperty("file", file);
        provider.addProperty("height", height);
        provider.addProperty("ascent", ascent);
        JsonArray chars = new JsonArray();
        for (char[] row : cells) {
            chars.add(new String(row));
        }
        provider.add("chars", chars);
        return provider;
    }

    private static byte[] shader(boolean hideLevel) {
        try (InputStream in = PackHud.class.getResourceAsStream("/shaders/rendertype_text.vsh")) {
            String source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return (hideLevel ? source.replace("//#define HIDE_LEVEL", "#define HIDE_LEVEL") : source)
                    .getBytes(StandardCharsets.UTF_8);
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
