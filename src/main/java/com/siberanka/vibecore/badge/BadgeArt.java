package com.siberanka.vibecore.badge;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.pack.AssetImage;
import com.siberanka.vibecore.pack.PixelColor;
import com.siberanka.vibecore.project.DefinitionFiles;
import com.siberanka.vibecore.project.Identifier;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Draws a badge picture from the {@code style} section of a badge file, so a
 * rank badge needs no image editor:
 *
 * <pre>
 * style:
 *   text: VIP                  # up to 16 characters; capitals, digits, Turkish letters, ★ ♦ ♥ ✔
 *   preset: gold               # gold, diamond, emerald, ruby, amethyst, iron, dark
 *   background: ["#ffc83d", "#e07b00"]   # one colour, two for a gradient, or none
 *   border: "#5d2f00"          # or none
 *   text-color: "#ffffff"      # one colour or two
 *   gradient: vertical         # vertical (row by row) or horizontal
 *   shadow: "#00000066"        # or none
 *   highlight: true            # lighter top line
 *   rounded: true
 *   icon: star.png             # from assets/images/, at most 16x9
 *   padding: 2                 # 1 to 6 pixels left and right
 *   spacing: 1                 # 0 to 3 pixels between letters
 *   height: 11                 # displayed height; 11 keeps the pixels sharp
 *   ascent: 9
 * </pre>
 */
public final class BadgeArt {

    public static final int HEIGHT = 11;
    public static final int MAX_TEXT = 16;
    private static final int MAX_ICON_WIDTH = 16;
    private static final int MAX_ICON_HEIGHT = 9;
    private static final int NONE = 0;
    private static final Set<String> KEYS = Set.of("text", "preset", "background", "border", "text-color",
            "gradient", "shadow", "highlight", "rounded", "icon", "padding", "spacing", "height", "ascent");

    /** Colours of a preset: background top and bottom, border and text. */
    private record Preset(int top, int bottom, int border, int text) {
    }

    private static final Map<String, Preset> PRESETS = new TreeMap<>(Map.of(
            "gold", new Preset(0xFFFFC83D, 0xFFE07B00, 0xFF6B3A00, 0xFFFFFFFF),
            "diamond", new Preset(0xFF4FE3F5, 0xFF1284C7, 0xFF0A3D66, 0xFFFFFFFF),
            "emerald", new Preset(0xFF4BE07A, 0xFF0F8F45, 0xFF07471F, 0xFFFFFFFF),
            "ruby", new Preset(0xFFFF6B6B, 0xFFB3122E, 0xFF560716, 0xFFFFFFFF),
            "amethyst", new Preset(0xFFC79BFF, 0xFF6B32C9, 0xFF2E1065, 0xFFFFFFFF),
            "iron", new Preset(0xFFE6E9EE, 0xFF9AA3AE, 0xFF3F4752, 0xFF20252C),
            "dark", new Preset(0xFF3A414D, 0xFF1C2027, 0xFF0A0C10, 0xFFFFFFFF)));

    /** A drawn badge and how the pack shows it. */
    public record Picture(Identifier badge, String glyph, AssetImage image, int height, int ascent) {
    }

    private BadgeArt() {
    }

    /** The glyph id of a badge drawn from its style. */
    public static String glyphId(Identifier badge) {
        return "badge_" + badge.path().replaceAll("[^a-z0-9_]", "_");
    }

    /** Draws every badge of the data folder that has a style, by glyph id. */
    public static Result<Map<String, Picture>> load(Path dataFolder) {
        List<Problem> problems = new ArrayList<>();
        Map<String, Picture> pictures = new LinkedHashMap<>();
        for (var entry : DefinitionFiles.read(dataFolder.resolve("badges"), "badges", problems).entrySet()) {
            if (!(entry.getValue().get("style") instanceof Map<?, ?> style)) {
                continue;
            }
            List<Problem> found = new ArrayList<>();
            Map<String, Object> copy = new LinkedHashMap<>();
            style.forEach((key, value) -> copy.put(String.valueOf(key), value));
            String glyph = glyphId(entry.getKey());
            if (glyph.length() > 32) {
                found.add(new Problem("style", "too-long", "badge file names with a style are at most 26 characters"));
            } else if (pictures.containsKey(glyph)) {
                found.add(new Problem("style", "duplicate", "another badge file also gives the glyph " + glyph));
            }
            Picture picture = draw(entry.getKey(), glyph, copy, dataFolder.resolve("assets").resolve("images"), found);
            if (found.isEmpty()) {
                pictures.put(glyph, picture);
            }
            problems.addAll(DefinitionFiles.label("badges", entry.getKey(), found));
        }
        return problems.isEmpty() ? Result.accepted(pictures) : Result.rejected(problems);
    }

    private static Picture draw(Identifier id, String glyph, Map<String, Object> style, Path images,
                                List<Problem> problems) {
        MapReader reader = MapReader.root(style);
        reader.rejectUnknownKeys(KEYS);
        String text = reader.text("text", "", MAX_TEXT);
        String presetName = reader.text("preset", "dark", 16);
        Preset preset = PRESETS.get(presetName);
        if (preset == null) {
            reader.report("preset", "format", "use one of " + PRESETS.keySet());
            preset = PRESETS.get("dark");
        }
        int[] background = colors(reader, style, "background", new int[] {preset.top(), preset.bottom()});
        int[] textColor = colors(reader, style, "text-color", new int[] {preset.text(), preset.text()});
        int border = color(reader, "border", preset.border());
        int shadow = color(reader, "shadow", 0x66000000);
        String gradient = reader.text("gradient", "vertical", 16);
        if (!gradient.equals("vertical") && !gradient.equals("horizontal")) {
            reader.report("gradient", "format", "use vertical or horizontal");
        }
        boolean highlight = reader.bool("highlight", true);
        boolean rounded = reader.bool("rounded", true);
        int padding = reader.integer("padding", 2, 1, 6);
        int spacing = reader.integer("spacing", 1, 0, 3);
        int height = reader.integer("height", HEIGHT, 4, 64);
        int ascent = reader.integer("ascent", Math.min(height, height * 9 / HEIGHT), -64, 64);
        if (ascent > height) {
            reader.report("ascent", "range", "must not be greater than height");
        }
        List<PixelFont.Letter> letters = new ArrayList<>();
        text.codePoints().forEach(codePoint -> PixelFont.letter(codePoint).ifPresentOrElse(letters::add,
                () -> reader.report("text", "character", "'" + Character.toString(codePoint)
                        + "' is not in the badge font")));
        BufferedImage icon = icon(reader, images);
        if (text.isEmpty() && icon == null && !style.containsKey("icon")) {
            reader.report("text", "missing", "a badge style needs text, an icon or both");
        }
        problems.addAll(reader.problems());
        if (!problems.isEmpty()) {
            return null;
        }
        BufferedImage image = render(letters, icon, background, textColor, border, shadow,
                gradient.equals("horizontal"), highlight, rounded, padding, spacing);
        Result<AssetImage> encoded = AssetImage.of("style", image);
        problems.addAll(encoded.problems());
        return encoded.isAccepted() ? new Picture(id, glyph, encoded.orThrow(), height, ascent) : null;
    }

    private static BufferedImage render(List<PixelFont.Letter> letters, BufferedImage icon, int[] background,
                                        int[] textColor, int border, int shadow, boolean horizontal,
                                        boolean highlight, boolean rounded, int padding, int spacing) {
        int textWidth = letters.stream().mapToInt(PixelFont.Letter::width).sum()
                + Math.max(0, letters.size() - 1) * spacing;
        int iconWidth = icon == null ? 0 : icon.getWidth() + (letters.isEmpty() ? 0 : 2);
        int width = 2 + 2 * padding + iconWidth + textWidth;
        BufferedImage image = new BufferedImage(width, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < width; x++) {
                boolean edge = x == 0 || y == 0 || x == width - 1 || y == HEIGHT - 1;
                double position = horizontal ? (double) x / Math.max(1, width - 1) : (double) y / (HEIGHT - 1);
                int color = PixelColor.mix(background[0], background[1], position);
                if (highlight && y == 1 && color >>> 24 != 0) {
                    color = PixelColor.mix(color, color | 0x00FFFFFF, 0.35);
                }
                if (edge && border != NONE) {
                    color = border;
                }
                boolean corner = (x == 0 || x == width - 1) && (y == 0 || y == HEIGHT - 1);
                image.setRGB(x, y, rounded && corner ? NONE : color);
            }
        }
        if (icon != null) {
            int top = (HEIGHT - icon.getHeight()) / 2;
            for (int y = 0; y < icon.getHeight(); y++) {
                for (int x = 0; x < icon.getWidth(); x++) {
                    int pixel = icon.getRGB(x, y);
                    if (pixel >>> 24 != 0) {
                        image.setRGB(1 + padding + x, top + y, pixel);
                    }
                }
            }
        }
        // shadow first, so no letter is covered by the shadow of its neighbour
        if (shadow != NONE) {
            text(image, letters, 2 + padding + iconWidth, 3, spacing, new int[] {shadow, shadow}, false);
        }
        text(image, letters, 1 + padding + iconWidth, 2, spacing, textColor, horizontal);
        return image;
    }

    private static void text(BufferedImage image, List<PixelFont.Letter> letters, int left, int top, int spacing,
                             int[] colors, boolean horizontal) {
        int width = letters.stream().mapToInt(PixelFont.Letter::width).sum()
                + Math.max(0, letters.size() - 1) * spacing;
        int x = left;
        for (PixelFont.Letter letter : letters) {
            for (int row = -1; row <= PixelFont.HEIGHT; row++) {
                String pixels = row < 0 ? letter.above() : row == PixelFont.HEIGHT ? letter.below()
                        : letter.rows()[row];
                for (int column = 0; pixels != null && column < pixels.length(); column++) {
                    if (pixels.charAt(column) == '#') {
                        double position = horizontal
                                ? (double) (x + column - left) / Math.max(1, width - 1)
                                : Math.clamp((double) row / (PixelFont.HEIGHT - 1), 0, 1);
                        set(image, x + column, top + row, PixelColor.mix(colors[0], colors[1], position));
                    }
                }
            }
            x += letter.width() + spacing;
        }
    }

    /** Draws one pixel over what is there, honouring a partly transparent colour. */
    private static void set(BufferedImage image, int x, int y, int color) {
        if (x >= image.getWidth() || y >= image.getHeight()) {
            return;
        }
        int under = image.getRGB(x, y);
        double alpha = (color >>> 24) / 255.0;
        int blended = under >>> 24 == 0 ? color : PixelColor.mix(under, color | 0xFF000000, alpha);
        image.setRGB(x, y, under >>> 24 == 0 ? blended : blended | under & 0xFF000000);
    }

    private static BufferedImage icon(MapReader reader, Path images) {
        String name = reader.text("icon", "", 128);
        if (name.isEmpty()) {
            return null;
        }
        try {
            Path file = AtomicFiles.resolveContained(images, name);
            if (!name.endsWith(".png") || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                    || Files.size(file) > AssetImage.MAX_BYTES) {
                reader.report("icon", "missing", "expected a PNG file below assets/images/");
                return null;
            }
            byte[] bytes = Files.readAllBytes(file);
            Result<AssetImage> read = AssetImage.read("icon", bytes, MAX_ICON_WIDTH, MAX_ICON_HEIGHT);
            if (!read.isAccepted()) {
                reader.report("icon", "dimensions", "expected a PNG of at most " + MAX_ICON_WIDTH + "x"
                        + MAX_ICON_HEIGHT);
                return null;
            }
            return read.orThrow().decode();
        } catch (IOException unsafe) {
            reader.report("icon", "path", "must be a plain file name below assets/images/");
            return null;
        }
    }

    /** One colour or a list of two; {@code none} is transparent. */
    private static int[] colors(MapReader reader, Map<String, Object> style, String key, int[] fallback) {
        Object raw = style.get(key);
        if (raw == null) {
            return fallback;
        }
        List<?> list = raw instanceof List<?> values ? values : List.of(raw);
        if (list.isEmpty() || list.size() > 2) {
            reader.report(key, "format", "expected one colour or two");
            return fallback;
        }
        int[] colors = new int[2];
        for (int index = 0; index < 2; index++) {
            Object value = list.get(Math.min(index, list.size() - 1));
            var parsed = "none".equals(value) ? java.util.OptionalInt.of(NONE)
                    : PixelColor.parse(value instanceof String text ? text : null);
            if (parsed.isEmpty()) {
                reader.report(key, "format", "expected colours such as \"#ffcc00\" or none");
                return fallback;
            }
            colors[index] = parsed.getAsInt();
        }
        return colors;
    }

    private static int color(MapReader reader, String key, int fallback) {
        String text = reader.text(key, "", 16);
        if (text.isEmpty()) {
            return fallback;
        }
        if (text.equals("none")) {
            return NONE;
        }
        var parsed = PixelColor.parse(text);
        if (parsed.isEmpty()) {
            reader.report(key, "format", "expected a colour such as \"#ffcc00\" or none");
        }
        return parsed.orElse(fallback);
    }
}
