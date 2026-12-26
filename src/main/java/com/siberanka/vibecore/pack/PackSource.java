package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.badge.BadgeArt;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.hologram.HologramArt;
import java.awt.image.BufferedImage;
import com.siberanka.vibecore.project.MigrationChain;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Pack content declared in {@code assets/pack.yml}, with images read from
 * {@code assets/images/}. Everything is validated before a pack is built.
 *
 * <pre>
 * schema-version: 1
 * glyphs:                       # characters of the vibecore:glyphs font
 *   coin: {image: coin.png, height: 8, ascent: 7}
 * items:                        # item models for the item_model component
 *   ruby: {texture: ruby.png}   # used as model: vibecore:ruby
 * backgrounds:                  # pictures behind menu and shop screens
 *   shop: {rows: 6, theme: dark}         # drawn by VibeCore
 *   vault: {image: vault.png}            # or your own picture
 * default-font: false           # true: also add the characters to minecraft:default
 * slot-highlight: none          # or "#ffffff80", or {back: a.png, front: b.png} (24x24)
 * merge:                        # other Java packs in assets/packs/, merged into the built pack
 *   - {file: other.zip, license: "CC BY 4.0, by Someone"}
 * merge-conflicts: reject       # or keep-first
 * hud: {}                       # see {@link PackHud}
 * hub-theme: dark               # the /vibecore admin look: dark, light or none (none when absent)
 * </pre>
 */
public record PackSource(Map<String, Glyph> glyphs, Map<String, Item> items, Map<String, Background> backgrounds,
                         boolean defaultFont, List<Merge> merges, boolean keepFirst, SlotHighlight slotHighlight,
                         PackHud hud, String hubTheme) {

    public static final MigrationChain SCHEMA = MigrationChain.of(1, List.of());
    public static final int MAX_ENTRIES = 512;
    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,32}");
    /** Item model that draws nothing, built into every pack that has a background. */
    public static final String INVISIBLE_ITEM = "invisible";
    /** Puts the top of a picture on the top edge of a chest screen. */
    public static final int DEFAULT_BACKGROUND_ASCENT = 13;
    /** Puts the left edge of a picture on the left edge of a chest screen. */
    public static final int DEFAULT_BACKGROUND_OFFSET = -8;

    /**
     * @param codepoint the character the glyph must get, or null for the next free one
     * @param source    author and licence of the picture, or empty
     */
    public record Glyph(String id, AssetImage image, int height, int ascent, Integer codepoint, String source) {
        public Glyph(String id, AssetImage image, int height, int ascent) {
            this(id, image, height, ascent, null, "");
        }
    }

    /**
     * Parses {@code U+E900}; null when it is outside the private use area that glyphs may use, which starts at
     * {@link GlyphMigration#FIRST_CODE_POINT}.
     */
    public static Integer codepoint(String text) {
        if (!text.matches("[Uu]\\+[EeFf][0-9A-Fa-f]{3}")) {
            return null;
        }
        int value = Integer.parseInt(text.substring(2), 16);
        return value >= GlyphMigration.FIRST_CODE_POINT && value <= GlyphMigration.LAST_CODE_POINT ? value : null;
    }

    public record Item(String id, AssetImage texture) {
    }

    /** A picture drawn behind an inventory title; {@code offsetX} moves it left (negative) or right. */
    /** {@code dark} is known for panels VibeCore draws; an own picture counts as not dark. */
    public record Background(String id, AssetImage image, int height, int ascent, int offsetX, boolean dark) {
    }

    /** Another pack to merge; {@code licence} is recorded in the pack's mapping file. */
    public record Merge(String file, String licence) {
    }

    /** Replaces the client's hover highlight of inventory slots. */
    public record SlotHighlight(AssetImage back, AssetImage front) {
    }

    /** A white square: coloured by the text colour, it is one cell of pixel art in text. */
    public static final String PIXEL = "vc_pixel";
    /** Half-size squares in the upper and lower half of a text line, for the badge preview in item lore. */
    public static final String HALF_TOP = "vc_pixel_top";
    public static final String HALF_BOTTOM = "vc_pixel_bottom";

    private static final int MAX_MERGES = 8;
    private static final int HIGHLIGHT_SIZE = 24;

    public PackSource {
        merges = List.copyOf(merges);
        // sorted, not Map.copyOf: that one iterates in an order that differs from one server start to the
        // next, which would change the built pack's bytes and hash
        glyphs = Collections.unmodifiableMap(new TreeMap<>(glyphs));
        items = Collections.unmodifiableMap(new TreeMap<>(items));
        backgrounds = Collections.unmodifiableMap(new TreeMap<>(backgrounds));
    }

    public PackSource(Map<String, Glyph> glyphs, Map<String, Item> items, Map<String, Background> backgrounds,
                      boolean defaultFont) {
        this(glyphs, items, backgrounds, defaultFont, List.of(), false, null, PackHud.empty(), "none");
    }

    public PackSource(Map<String, Glyph> glyphs, Map<String, Item> items) {
        this(glyphs, items, Map.of(), false);
    }

    public static PackSource empty() {
        return new PackSource(Map.of(), Map.of());
    }

    private static boolean editorEnabled(Path dataFolder) {
        Path config = dataFolder.resolve("config.yml");
        Map<String, Object> document = Files.exists(config, LinkOption.NOFOLLOW_LINKS)
                ? CoreStateLoader.readYaml(config, "config.yml", new ArrayList<>()) : null;
        return document != null && document.get("modules") instanceof Map<?, ?> modules
                && Boolean.TRUE.equals(modules.get("editor"));
    }

    public static Result<PackSource> load(Path dataFolder) {
        Result<Map<String, BadgeArt.Picture>> badges = BadgeArt.load(dataFolder);
        if (!badges.isAccepted()) {
            return Result.rejected(badges.problems());
        }
        Result<HologramArt.Glyphs> holograms = HologramArt.load(dataFolder);
        if (!holograms.isAccepted()) {
            return Result.rejected(holograms.problems());
        }
        Map<String, Glyph> generated = badgeGlyphs(badges.orThrow());
        generated.putAll(holograms.orThrow().glyphs());
        List<Problem> problems = new ArrayList<>();
        Path assets = dataFolder.resolve("assets");
        Path file = assets.resolve("pack.yml");
        Map<String, Object> document = null;
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            document = CoreStateLoader.readYaml(file, "assets/pack.yml", problems);
            if (document == null) {
                return Result.rejected(problems);
            }
        }
        // The editor's badge preview needs pixel characters. They are added only when the editor or the hub
        // theme is in use, so a pack of an existing install does not change just because it has badges.
        boolean previews = !badges.orThrow().isEmpty() && (editorEnabled(dataFolder)
                || document != null && !"none".equals(document.getOrDefault("hub-theme", "none")));
        if (previews || holograms.orThrow().faces()) {
            generated.put(PIXEL, square(PIXEL, 10, 10, 7));
        }
        if (previews) {
            // the client refuses a whole font whose ascent is above a character's height, so the upper square
            // is 7 high with its two lowest rows empty
            generated.put(HALF_TOP, square(HALF_TOP, 5, 7, 7));
            generated.put(HALF_BOTTOM, square(HALF_BOTTOM, 5, 5, 2));
        }
        if (document == null) {
            List<Problem> found = new ArrayList<>();
            PackHud hud = PackHud.load(dataFolder, null, found);
            if (!found.isEmpty()) {
                return Result.rejected(found);
            }
            generated.putAll(hud.glyphs());
            return Result.accepted(new PackSource(generated, Map.of(), Map.of(), false, List.of(), false, null, hud,
                    "none"));
        }
        Result<Map<String, Object>> migrated = SCHEMA.migrate(document);
        if (!migrated.isAccepted()) {
            return Result.rejected(prefix(migrated.problems()));
        }
        MapReader root = MapReader.root(migrated.orThrow());
        root.rejectUnknownKeys(Set.of(MigrationChain.VERSION_KEY, "glyphs", "items", "backgrounds",
                "default-font", "slot-highlight", "merge", "merge-conflicts", "hud", "hub-theme"));
        Path images = assets.resolve("images");
        Map<String, Glyph> glyphs = new TreeMap<>();
        Map<String, Item> items = new TreeMap<>();
        MapReader glyphSection = root.section("glyphs");
        MapReader itemSection = root.section("items");
        MapReader backgroundSection = root.section("backgrounds");
        boolean defaultFont = root.bool("default-font", false);
        if (glyphSection.keys().size() + itemSection.keys().size() + backgroundSection.keys().size() > MAX_ENTRIES) {
            problems.add(new Problem("assets/pack.yml", "size-limit", "more than " + MAX_ENTRIES + " entries"));
            return Result.rejected(problems);
        }
        for (String id : glyphSection.keys()) {
            String path = "assets/pack.yml: glyphs." + id;
            MapReader entry = glyphSection.section(id);
            entry.rejectUnknownKeys(Set.of("image", "qr", "height", "ascent", "codepoint", "source"));
            String pinned = entry.text("codepoint", "", 8);
            Integer codepoint = codepoint(pinned);
            if (!pinned.isEmpty() && codepoint == null) {
                entry.report("codepoint", "format", "expected a code point from U+E200 to U+F8FF");
            }
            String source = entry.text("source", "", 256);
            String image = entry.text("image", "", 128);
            String qr = entry.text("qr", "", QrCode.MAX_BYTES);
            int height = entry.integer("height", qr.isEmpty() ? 8 : 64, 1, 256);
            int ascent = entry.integer("ascent", 7, -256, 256);
            if (ascent > height) {
                entry.report("ascent", "range", "must not be greater than height");
            }
            if (!ID.matcher(id).matches()) {
                problems.add(new Problem(path, "format", "ids must match [a-z0-9_]{1,32}"));
            }
            Result<AssetImage> read = qr.isEmpty() ? readImage(images, image, path + ".image", 256, 256)
                    : qr(path + ".qr", image, qr);
            problems.addAll(read.problems());
            if (read.isAccepted() && ID.matcher(id).matches()) {
                glyphs.put(id, new Glyph(id, read.orThrow(), height, ascent, codepoint, source));
            }
        }
        for (String id : itemSection.keys()) {
            String path = "assets/pack.yml: items." + id;
            MapReader entry = itemSection.section(id);
            entry.rejectUnknownKeys(Set.of("texture"));
            String texture = entry.text("texture", "", 128);
            if (!ID.matcher(id).matches()) {
                problems.add(new Problem(path, "format", "ids must match [a-z0-9_]{1,32}"));
            } else if (id.equals(INVISIBLE_ITEM)) {
                problems.add(new Problem(path, "reserved", "'invisible' is built in; choose another id"));
            }
            Result<AssetImage> read = readImage(images, texture, path + ".texture", 512, 512 * 32);
            problems.addAll(read.problems());
            if (read.isAccepted() && ID.matcher(id).matches()) {
                items.put(id, new Item(id, read.orThrow()));
            }
        }
        generated.forEach((id, glyph) -> {
            if (glyphs.putIfAbsent(id, glyph) != null) {
                problems.add(new Problem("assets/pack.yml: glyphs." + id, "duplicate",
                        "a generated badge or hologram picture already uses this id"));
            }
        });
        Map<String, Background> backgrounds = new TreeMap<>();
        for (String id : backgroundSection.keys()) {
            background(images, id, backgroundSection.section(id), problems)
                    .ifPresent(value -> backgrounds.put(id, value));
        }
        List<Merge> merges = merges(migrated.orThrow().get("merge"), problems);
        String onConflict = root.text("merge-conflicts", "reject", 16);
        if (!onConflict.equals("reject") && !onConflict.equals("keep-first")) {
            root.report("merge-conflicts", "format", "use reject or keep-first");
        }
        String hubTheme = root.text("hub-theme", "none", 16);
        if (!Set.of("dark", "light", "none").contains(hubTheme)) {
            root.report("hub-theme", "format", "use dark, light or none");
        }
        SlotHighlight highlight = slotHighlight(images, migrated.orThrow().get("slot-highlight"), problems);
        PackHud hud = PackHud.load(dataFolder, migrated.orThrow().get("hud"), problems);
        glyphs.putAll(hud.glyphs());
        problems.addAll(prefix(root.problems()));
        if (!problems.isEmpty()) {
            return Result.rejected(problems);
        }
        return Result.accepted(new PackSource(glyphs, items, backgrounds, defaultFont, merges,
                onConflict.equals("keep-first"), highlight, hud, hubTheme));
    }

    private static List<Merge> merges(Object raw, List<Problem> problems) {
        List<Merge> merges = new ArrayList<>();
        if (raw == null) {
            return merges;
        }
        if (!(raw instanceof List<?> list) || list.size() > MAX_MERGES) {
            problems.add(new Problem("assets/pack.yml: merge", "format",
                    "expected a list of at most " + MAX_MERGES + " packs"));
            return merges;
        }
        for (int index = 0; index < list.size(); index++) {
            String path = "assets/pack.yml: merge." + index;
            if (!(list.get(index) instanceof Map<?, ?> map) || !(map.get("file") instanceof String file)
                    || !file.matches("[A-Za-z0-9_ .+-]{1,64}\\.zip")
                    || !Set.of("file", "license").containsAll(map.keySet())) {
                problems.add(new Problem(path, "format", "expected {file: name.zip, license: \"...\"}"));
                continue;
            }
            Object licence = map.get("license");
            if (licence != null && !(licence instanceof String text && text.length() <= 256)) {
                problems.add(new Problem(path + ".license", "format", "expected up to 256 characters"));
                continue;
            }
            merges.add(new Merge(file, licence == null ? "" : (String) licence));
        }
        return merges;
    }

    private static SlotHighlight slotHighlight(Path images, Object raw, List<Problem> problems) {
        String path = "assets/pack.yml: slot-highlight";
        if (raw == null || "vanilla".equals(raw)) {
            return null;
        }
        if (raw instanceof String text) {
            var color = "none".equals(text) ? java.util.OptionalInt.of(0) : PixelColor.parse(text);
            if (color.isEmpty()) {
                problems.add(new Problem(path, "format", "use vanilla, none, a colour or {back: .., front: ..}"));
                return null;
            }
            // the sprite is nine-sliced with a 4 pixel border around the 16x16 slot
            var back = new java.awt.image.BufferedImage(HIGHLIGHT_SIZE, HIGHLIGHT_SIZE,
                    java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 4; y < 20; y++) {
                for (int x = 4; x < 20; x++) {
                    back.setRGB(x, y, color.getAsInt());
                }
            }
            var front = new java.awt.image.BufferedImage(HIGHLIGHT_SIZE, HIGHLIGHT_SIZE,
                    java.awt.image.BufferedImage.TYPE_INT_ARGB);
            Result<AssetImage> drawnBack = AssetImage.of(path, back);
            Result<AssetImage> drawnFront = AssetImage.of(path, front);
            return new SlotHighlight(drawnBack.orThrow(), drawnFront.orThrow());
        }
        if (raw instanceof Map<?, ?> map && map.keySet().equals(Set.of("back", "front"))
                && map.get("back") instanceof String back && map.get("front") instanceof String front) {
            Result<AssetImage> readBack = readImage(images, back, path + ".back", HIGHLIGHT_SIZE, HIGHLIGHT_SIZE);
            Result<AssetImage> readFront = readImage(images, front, path + ".front", HIGHLIGHT_SIZE, HIGHLIGHT_SIZE);
            problems.addAll(readBack.problems());
            problems.addAll(readFront.problems());
            return readBack.isAccepted() && readFront.isAccepted()
                    ? new SlotHighlight(readBack.orThrow(), readFront.orThrow()) : null;
        }
        problems.add(new Problem(path, "format", "use vanilla, none, a colour or {back: .., front: ..}"));
        return null;
    }

    private static Result<AssetImage> qr(String path, String image, String text) {
        if (!image.isEmpty() || !QrCode.fits(text)) {
            return Result.rejected(path, "source", "set either image or a qr text of up to " + QrCode.MAX_BYTES
                    + " bytes");
        }
        return AssetImage.of(path, QrCode.image(text));
    }

    /**
     * A white square of {@code size} font pixels at the top of a character {@code height} high; the text colour
     * gives it any colour.
     */
    private static Glyph square(String id, int size, int height, int ascent) {
        BufferedImage white = new BufferedImage(size, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                white.setRGB(x, y, -1);
            }
        }
        return new Glyph(id, AssetImage.of(id, white).orThrow(), height, ascent);
    }

    private static Map<String, Glyph> badgeGlyphs(Map<String, BadgeArt.Picture> pictures) {
        Map<String, Glyph> glyphs = new TreeMap<>();
        pictures.forEach((id, picture) ->
                glyphs.put(id, new Glyph(id, picture.image(), picture.height(), picture.ascent(),
                        picture.codepoint(), picture.source())));
        return glyphs;
    }

    /** One background: an image file, or a panel drawn for a chest screen of {@code rows} rows. */
    private static Optional<Background> background(Path images, String id, MapReader entry, List<Problem> problems) {
        String path = "assets/pack.yml: backgrounds." + id;
        entry.rejectUnknownKeys(Set.of("image", "rows", "theme", "fill", "border", "slot", "height", "ascent",
                "offset-x"));
        if (!ID.matcher(id).matches()) {
            problems.add(new Problem(path, "format", "ids must match [a-z0-9_]{1,32}"));
            return Optional.empty();
        }
        String file = entry.text("image", "", 128);
        boolean drawn = entry.has("rows");
        if (drawn != file.isEmpty()) {
            problems.add(new Problem(path, "source", "set exactly one of image or rows"));
            return Optional.empty();
        }
        boolean[] dark = new boolean[1];
        Result<AssetImage> read = drawn ? panel(path, entry, dark)
                : readImage(images, file, path + ".image", 256, 256);
        problems.addAll(read.problems());
        if (!read.isAccepted()) {
            return Optional.empty();
        }
        int height = entry.integer("height", read.orThrow().height(), 1, 256);
        int ascent = entry.integer("ascent", DEFAULT_BACKGROUND_ASCENT, -256, 256);
        int offset = entry.integer("offset-x", DEFAULT_BACKGROUND_OFFSET, -256, 256);
        if (ascent > height) {
            entry.report("ascent", "range", "must not be greater than height");
        }
        return Optional.of(new Background(id, read.orThrow(), height, ascent, offset, dark[0]));
    }

    private static Result<AssetImage> panel(String path, MapReader entry, boolean[] dark) {
        int rows = entry.integer("rows", 3, 1, 6);
        String name = entry.text("theme", "dark", 16);
        if (!name.equals("dark") && !name.equals("light")) {
            entry.report("theme", "format", "use dark or light");
        }
        GuiPanel.Theme base = name.equals("light") ? GuiPanel.Theme.LIGHT : GuiPanel.Theme.DARK;
        GuiPanel.Theme theme = new GuiPanel.Theme(color(entry, "fill", base.fill()),
                color(entry, "border", base.border()), color(entry, "slot", base.slot()), base.slotShade());
        dark[0] = theme.dark();
        return AssetImage.of(path, GuiPanel.draw(rows, theme));
    }

    private static int color(MapReader entry, String key, int fallback) {
        String text = entry.text(key, "", 16);
        if (text.isEmpty()) {
            return fallback;
        }
        var parsed = PixelColor.parse(text);
        if (parsed.isEmpty()) {
            entry.report(key, "format", "expected a colour such as \"#1e232b\" or \"#1e232bcc\"");
        }
        return parsed.orElse(fallback);
    }

    private static List<Problem> prefix(List<Problem> found) {
        return found.stream()
                .map(problem -> new Problem("assets/pack.yml: " + problem.path(), problem.code(), problem.detail()))
                .distinct().toList();
    }

    private static Result<AssetImage> readImage(Path images, String name, String path, int maxWidth, int maxHeight) {
        if (name.isEmpty() || !name.endsWith(".png")) {
            return Result.rejected(path, "missing", "expected a .png file name below assets/images/");
        }
        try {
            Path file = AtomicFiles.resolveContained(images, name);
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                return Result.rejected(path, "missing", name + " does not exist");
            }
            if (Files.size(file) > AssetImage.MAX_BYTES) {
                return Result.rejected(path, "size", "larger than " + AssetImage.MAX_BYTES + " bytes");
            }
            return AssetImage.read(path, Files.readAllBytes(file), maxWidth, maxHeight);
        } catch (IOException unsafe) {
            return Result.rejected(path, "path", "must be a plain file name below assets/images/");
        }
    }
}
