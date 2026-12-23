package com.siberanka.vibecore.pack;

import com.siberanka.vibecore.badge.BadgeArt;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.MigrationChain;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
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
 * </pre>
 */
public record PackSource(Map<String, Glyph> glyphs, Map<String, Item> items, Map<String, Background> backgrounds,
                         boolean defaultFont) {

    public static final MigrationChain SCHEMA = MigrationChain.of(1, List.of());
    public static final int MAX_ENTRIES = 512;
    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,32}");
    /** Item model that draws nothing, built into every pack that has a background. */
    public static final String INVISIBLE_ITEM = "invisible";
    /** Puts the top of a picture on the top edge of a chest screen. */
    public static final int DEFAULT_BACKGROUND_ASCENT = 13;
    /** Puts the left edge of a picture on the left edge of a chest screen. */
    public static final int DEFAULT_BACKGROUND_OFFSET = -8;

    public record Glyph(String id, AssetImage image, int height, int ascent) {
    }

    public record Item(String id, AssetImage texture) {
    }

    /** A picture drawn behind an inventory title; {@code offsetX} moves it left (negative) or right. */
    public record Background(String id, AssetImage image, int height, int ascent, int offsetX) {
    }

    public PackSource {
        glyphs = Map.copyOf(new TreeMap<>(glyphs));
        items = Map.copyOf(new TreeMap<>(items));
        backgrounds = Map.copyOf(new TreeMap<>(backgrounds));
    }

    public PackSource(Map<String, Glyph> glyphs, Map<String, Item> items) {
        this(glyphs, items, Map.of(), false);
    }

    public static PackSource empty() {
        return new PackSource(Map.of(), Map.of());
    }

    public static Result<PackSource> load(Path dataFolder) {
        Result<Map<String, BadgeArt.Picture>> badges = BadgeArt.load(dataFolder);
        if (!badges.isAccepted()) {
            return Result.rejected(badges.problems());
        }
        Path assets = dataFolder.resolve("assets");
        Path file = assets.resolve("pack.yml");
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            return Result.accepted(new PackSource(badgeGlyphs(badges.orThrow()), Map.of()));
        }
        List<Problem> problems = new ArrayList<>();
        Map<String, Object> document = CoreStateLoader.readYaml(file, "assets/pack.yml", problems);
        if (document == null) {
            return Result.rejected(problems);
        }
        Result<Map<String, Object>> migrated = SCHEMA.migrate(document);
        if (!migrated.isAccepted()) {
            return Result.rejected(prefix(migrated.problems()));
        }
        MapReader root = MapReader.root(migrated.orThrow());
        root.rejectUnknownKeys(Set.of(MigrationChain.VERSION_KEY, "glyphs", "items", "backgrounds",
                "default-font"));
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
            entry.rejectUnknownKeys(Set.of("image", "height", "ascent"));
            String image = entry.text("image", "", 128);
            int height = entry.integer("height", 8, 1, 256);
            int ascent = entry.integer("ascent", 7, -256, 256);
            if (ascent > height) {
                entry.report("ascent", "range", "must not be greater than height");
            }
            if (!ID.matcher(id).matches()) {
                problems.add(new Problem(path, "format", "ids must match [a-z0-9_]{1,32}"));
            }
            Result<AssetImage> read = readImage(images, image, path + ".image", 256, 256);
            problems.addAll(read.problems());
            if (read.isAccepted() && ID.matcher(id).matches()) {
                glyphs.put(id, new Glyph(id, read.orThrow(), height, ascent));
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
        badgeGlyphs(badges.orThrow()).forEach((id, glyph) -> {
            if (glyphs.putIfAbsent(id, glyph) != null) {
                problems.add(new Problem("assets/pack.yml: glyphs." + id, "duplicate",
                        "a badge with a style already uses this id"));
            }
        });
        Map<String, Background> backgrounds = new TreeMap<>();
        for (String id : backgroundSection.keys()) {
            background(images, id, backgroundSection.section(id), problems)
                    .ifPresent(value -> backgrounds.put(id, value));
        }
        problems.addAll(prefix(root.problems()));
        if (!problems.isEmpty()) {
            return Result.rejected(problems);
        }
        return Result.accepted(new PackSource(glyphs, items, backgrounds, defaultFont));
    }

    private static Map<String, Glyph> badgeGlyphs(Map<String, BadgeArt.Picture> pictures) {
        Map<String, Glyph> glyphs = new TreeMap<>();
        pictures.forEach((id, picture) ->
                glyphs.put(id, new Glyph(id, picture.image(), picture.height(), picture.ascent())));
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
        Result<AssetImage> read = drawn ? panel(path, entry) : readImage(images, file, path + ".image", 256, 256);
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
        return Optional.of(new Background(id, read.orThrow(), height, ascent, offset));
    }

    private static Result<AssetImage> panel(String path, MapReader entry) {
        int rows = entry.integer("rows", 3, 1, 6);
        String name = entry.text("theme", "dark", 16);
        if (!name.equals("dark") && !name.equals("light")) {
            entry.report("theme", "format", "use dark or light");
        }
        GuiPanel.Theme base = name.equals("light") ? GuiPanel.Theme.LIGHT : GuiPanel.Theme.DARK;
        GuiPanel.Theme theme = new GuiPanel.Theme(color(entry, "fill", base.fill()),
                color(entry, "border", base.border()), color(entry, "slot", base.slot()), base.slotShade());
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
