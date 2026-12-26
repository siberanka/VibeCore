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
 *   ascent: 9                  # baseline: pixels of the picture above the text line
 *   width: 40                  # least width in pixels; the content is centred
 *   left-spacing: 2            # empty pixels before the picture
 *   hue: 120                   # turns every colour, -180 to 180 degrees
 *   codepoint: "U+E900"        # fixes the glyph's character
 * </pre>
 *
 * <p>{@code layers} replaces the fixed drawing order with a list, drawn from
 * the first entry to the last on a canvas of {@code width} by {@code rows}
 * pixels. Each layer has a {@code type} (frame, highlight, shadow, text, icon,
 * image or painting), {@code visible}, {@code opacity} and {@code x}/{@code y};
 * the style's colours are the defaults of the layers. See {@link Painting}.
 */
public final class BadgeArt {

    public static final int HEIGHT = 11;
    public static final int MAX_TEXT = 16;
    private static final int MAX_ICON_WIDTH = 16;
    private static final int MAX_ICON_HEIGHT = 9;
    private static final int NONE = 0;
    private static final int MAX_WIDTH = 256;
    private static final int MAX_ROWS = 32;
    private static final int MAX_LAYERS = 16;
    private static final Set<String> KEYS = Set.of("text", "preset", "background", "border", "text-color",
            "gradient", "shadow", "highlight", "rounded", "icon", "padding", "spacing", "height", "ascent",
            "width", "rows", "left-spacing", "hue", "codepoint", "layers");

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
    public record Picture(Identifier badge, String glyph, AssetImage image, int height, int ascent,
                          Integer codepoint, String source) {
    }

    private BadgeArt() {
    }

    /** The glyph id of a badge drawn from its style. */
    public static String glyphId(Identifier badge) {
        return "badge_" + badge.path().replaceAll("[^a-z0-9_]", "_");
    }

    /** Draws a style that is not saved yet, for the editor's preview. */
    public static Result<BufferedImage> preview(Map<?, ?> style, Path images) {
        List<Problem> problems = new ArrayList<>();
        Map<String, Object> copy = new LinkedHashMap<>();
        style.forEach((key, value) -> copy.put(String.valueOf(key), value));
        Picture picture = draw(new Identifier("vibecore", "preview"), "badge_preview", copy, "", images, problems);
        return picture == null || !problems.isEmpty() ? Result.rejected(problems)
                : Result.accepted(picture.image().decode());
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
            String source = entry.getValue().get("source") instanceof String text && text.length() <= 256 ? text : "";
            Picture picture = draw(entry.getKey(), glyph, copy, source,
                    dataFolder.resolve("assets").resolve("images"), found);
            if (found.isEmpty()) {
                pictures.put(glyph, picture);
            }
            problems.addAll(DefinitionFiles.label("badges", entry.getKey(), found));
        }
        return problems.isEmpty() ? Result.accepted(pictures) : Result.rejected(problems);
    }

    private static Picture draw(Identifier id, String glyph, Map<String, Object> style, String source, Path images,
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
        boolean layered = style.containsKey("layers");
        if (!layered && style.containsKey("rows")) {
            reader.report("rows", "source", "is the canvas height of layers");
        }
        int rows = layered ? reader.integer("rows", HEIGHT, 4, MAX_ROWS) : HEIGHT;
        int requested = reader.integer("width", 0, 0, MAX_WIDTH);
        int leftSpacing = reader.integer("left-spacing", 0, 0, 32);
        int hue = reader.integer("hue", 0, -180, 180);
        String pinned = reader.text("codepoint", "", 8);
        var codepoint = com.siberanka.vibecore.pack.PackSource.codepoint(pinned);
        if (!pinned.isEmpty() && codepoint == null) {
            reader.report("codepoint", "format", "expected a private use code point from U+E200 to U+F8FF");
        }
        int height = reader.integer("height", rows, 4, 64);
        int ascent = reader.integer("ascent", Math.min(height, height * 9 / HEIGHT), -64, 64);
        if (ascent > height) {
            reader.report("ascent", "range", "must not be greater than height");
        }
        List<PixelFont.Letter> letters = letters(reader, text);
        BufferedImage icon = icon(reader, images, reader.text("icon", "", 128));
        if (!layered && text.isEmpty() && icon == null && !style.containsKey("icon")) {
            reader.report("text", "missing", "a badge style needs text, an icon or both");
        }
        BufferedImage image = null;
        if (layered) {
            Defaults defaults = new Defaults(text, background, textColor, border, shadow,
                    gradient.equals("horizontal"), rounded, padding, spacing);
            if (reader.problems().isEmpty()) {
                image = compose(reader, style.get("layers"), defaults, images, requested, rows);
            }
        } else if (reader.problems().isEmpty()) {
            image = render(letters, icon, background, textColor, border, shadow,
                    gradient.equals("horizontal"), highlight, rounded, padding, spacing, requested);
        }
        if (image != null && image.getWidth() + leftSpacing > MAX_WIDTH) {
            reader.report("width", "range", "the picture is wider than " + MAX_WIDTH + " pixels");
        }
        problems.addAll(reader.problems());
        if (!problems.isEmpty()) {
            return null;
        }
        rotateHue(image, hue);
        if (leftSpacing > 0) {
            BufferedImage padded = new BufferedImage(image.getWidth() + leftSpacing, image.getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            over(padded, image, leftSpacing, 0, 1);
            image = padded;
        }
        Result<AssetImage> encoded = AssetImage.of("style", image);
        problems.addAll(encoded.problems());
        return encoded.isAccepted() ? new Picture(id, glyph, encoded.orThrow(), height, ascent, codepoint, source)
                : null;
    }

    private static List<PixelFont.Letter> letters(MapReader reader, String text) {
        List<PixelFont.Letter> letters = new ArrayList<>();
        text.codePoints().forEach(codePoint -> PixelFont.letter(codePoint).ifPresentOrElse(letters::add,
                () -> reader.report("text", "character", "'" + Character.toString(codePoint)
                        + "' is not in the badge font")));
        return letters;
    }

    private static int textWidth(List<PixelFont.Letter> letters, int spacing) {
        return letters.stream().mapToInt(PixelFont.Letter::width).sum()
                + Math.max(0, letters.size() - 1) * spacing;
    }

    /** The style's own values, which the layers start from. */
    private record Defaults(String text, int[] background, int[] textColor, int border, int shadow,
                            boolean horizontal, boolean rounded, int padding, int spacing) {
    }

    /** One checked layer, ready to draw once the canvas width is known. */
    private record Layer(int width, double opacity, java.util.function.Function<BufferedImage, BufferedImage> draw,
                         int x, int y) {
    }

    private static BufferedImage compose(MapReader reader, Object raw, Defaults defaults, Path images,
                                         int requested, int rows) {
        if (!(raw instanceof List<?> list) || list.isEmpty() || list.size() > MAX_LAYERS) {
            reader.report("layers", "format", "expected 1 to " + MAX_LAYERS + " layers");
            return null;
        }
        List<Layer> layers = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            if (!(list.get(index) instanceof Map<?, ?> entry)) {
                reader.report("layers." + index, "type", "expected a layer such as {type: frame}");
                continue;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            entry.forEach((key, value) -> map.put(String.valueOf(key), value));
            MapReader layer = MapReader.root(map);
            Layer parsed = layer(layer, map, defaults, images, rows);
            String at = "layers." + index + ".";
            layer.problems().forEach(problem ->
                    reader.report(at + problem.path(), problem.code(), problem.detail()));
            if (parsed != null && layer.problems().isEmpty() && layer.bool("visible", true)) {
                layers.add(parsed);
            }
        }
        if (!reader.problems().isEmpty()) {
            return null;
        }
        int width = requested > 0 ? requested : layers.stream().mapToInt(Layer::width).max().orElse(0);
        if (width < 1 || width > MAX_WIDTH) {
            reader.report("width", "range", "set a width from 1 to " + MAX_WIDTH);
            return null;
        }
        BufferedImage canvas = new BufferedImage(width, rows, BufferedImage.TYPE_INT_ARGB);
        for (Layer layer : layers) {
            try {
                over(canvas, layer.draw().apply(canvas), layer.x(), layer.y(), layer.opacity());
            } catch (Painting.Invalid invalid) {
                reader.report("layers", "painting", invalid.getMessage());
                return null;
            }
        }
        return canvas;
    }

    private static Layer layer(MapReader layer, Map<String, Object> map, Defaults defaults, Path images, int rows) {
        String type = layer.text("type", "", 16);
        Set<String> keys = new java.util.HashSet<>(Set.of("type", "visible", "opacity", "x", "y"));
        layer.bool("visible", true);
        double opacity = 1;
        if (map.get("opacity") instanceof Number value && value.doubleValue() >= 0 && value.doubleValue() <= 1) {
            opacity = value.doubleValue();
        } else if (map.containsKey("opacity")) {
            layer.report("opacity", "range", "must be from 0 to 1");
        }
        int x = layer.integer("x", 0, -MAX_WIDTH, MAX_WIDTH);
        int y = layer.integer("y", 0, -MAX_ROWS, MAX_ROWS);
        switch (type) {
            case "frame" -> {
                keys.addAll(Set.of("background", "border", "gradient", "rounded"));
                int[] fill = colors(layer, map, "background", defaults.background());
                int edge = color(layer, "border", defaults.border());
                boolean across = gradient(layer, defaults.horizontal());
                boolean round = layer.bool("rounded", defaults.rounded());
                layer.rejectUnknownKeys(keys);
                return new Layer(0, opacity, canvas -> frame(canvas.getWidth(), rows, fill, edge, across, false,
                        round), x, y);
            }
            case "highlight" -> {
                keys.add("color");
                int tint = color(layer, "color", 0x59FFFFFF);
                layer.rejectUnknownKeys(keys);
                return new Layer(0, opacity, canvas -> {
                    BufferedImage line = blank(canvas);
                    for (int column = 1; column < canvas.getWidth() - 1; column++) {
                        line.setRGB(column, 1, tint);
                    }
                    return line;
                }, x, y);
            }
            case "text", "shadow" -> {
                boolean shadow = type.equals("shadow");
                keys.addAll(Set.of("text", "color", "gradient", "spacing"));
                List<PixelFont.Letter> letters = letters(layer, layer.text("text", defaults.text(), MAX_TEXT));
                if (letters.isEmpty()) {
                    layer.report("text", "missing", "a " + type + " layer needs text");
                }
                int fallback = defaults.shadow() == NONE ? 0x66000000 : defaults.shadow();
                int[] tint = colors(layer, map, "color",
                        shadow ? new int[] {fallback, fallback} : defaults.textColor());
                boolean across = gradient(layer, defaults.horizontal());
                int spacing = layer.integer("spacing", defaults.spacing(), 0, 3);
                layer.rejectUnknownKeys(keys);
                int length = textWidth(letters, spacing);
                int step = shadow ? 1 : 0;
                return new Layer(length + 2 + 2 * defaults.padding(), opacity, canvas -> {
                    BufferedImage drawn = blank(canvas);
                    int top = (rows - PixelFont.HEIGHT) / 2 + step;
                    text(drawn, letters, (canvas.getWidth() - length) / 2 + step, top, spacing, tint, across);
                    return drawn;
                }, x, y);
            }
            case "icon", "image" -> {
                boolean small = type.equals("icon");
                keys.add("image");
                BufferedImage picture = icon(layer, images, layer.text("image", "", 128),
                        small ? MAX_ICON_WIDTH : MAX_WIDTH, small ? MAX_ICON_HEIGHT : MAX_ROWS);
                if (picture == null) {
                    if (!map.containsKey("image")) {
                        layer.report("image", "missing", "an " + type + " layer needs an image");
                    }
                    return null;
                }
                layer.rejectUnknownKeys(keys);
                int left = small ? 1 + defaults.padding() : 0;
                int top = small ? (rows - picture.getHeight()) / 2 : 0;
                return new Layer(Math.max(0, x) + picture.getWidth() + 2 * left, opacity, canvas -> picture,
                        left + x, top + y);
            }
            case "painting" -> {
                keys.add("ops");
                layer.rejectUnknownKeys(keys);
                if (!(map.get("ops") instanceof List<?> operations)) {
                    layer.report("ops", "missing", "a painting layer needs a list of operations");
                    return null;
                }
                return new Layer(0, opacity, canvas -> Painting.paint(operations, canvas), x, y);
            }
            default -> {
                layer.report("type", "format", "use frame, highlight, shadow, text, icon, image or painting");
                return null;
            }
        }
    }

    private static boolean gradient(MapReader reader, boolean fallback) {
        String gradient = reader.text("gradient", fallback ? "horizontal" : "vertical", 16);
        if (!gradient.equals("vertical") && !gradient.equals("horizontal")) {
            reader.report("gradient", "format", "use vertical or horizontal");
        }
        return gradient.equals("horizontal");
    }

    private static BufferedImage blank(BufferedImage like) {
        return new BufferedImage(like.getWidth(), like.getHeight(), BufferedImage.TYPE_INT_ARGB);
    }

    /** Composites {@code top} onto {@code canvas} at an offset with an opacity. */
    private static void over(BufferedImage canvas, BufferedImage top, int left, int down, double opacity) {
        for (int y = 0; y < top.getHeight(); y++) {
            for (int x = 0; x < top.getWidth(); x++) {
                int color = top.getRGB(x, y);
                int alpha = (int) Math.round((color >>> 24) * opacity);
                int toX = x + left;
                int toY = y + down;
                if (alpha == 0 || toX < 0 || toY < 0 || toX >= canvas.getWidth() || toY >= canvas.getHeight()) {
                    continue;
                }
                int under = canvas.getRGB(toX, toY);
                double above = alpha / 255.0;
                double rest = (under >>> 24) / 255.0 * (1 - above);
                double total = above + rest;
                int blended = (int) Math.round(total * 255) << 24;
                for (int shift = 0; shift <= 16; shift += 8) {
                    blended |= (int) Math.round(((color >>> shift & 0xFF) * above
                            + (under >>> shift & 0xFF) * rest) / total) << shift;
                }
                canvas.setRGB(toX, toY, blended);
            }
        }
    }

    private static void rotateHue(BufferedImage image, int degrees) {
        if (degrees == 0) {
            return;
        }
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int color = image.getRGB(x, y);
                float[] hsb = java.awt.Color.RGBtoHSB(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, null);
                int turned = java.awt.Color.HSBtoRGB(hsb[0] + degrees / 360f, hsb[1], hsb[2]);
                image.setRGB(x, y, color & 0xFF000000 | turned & 0x00FFFFFF);
            }
        }
    }

    private static BufferedImage frame(int width, int rows, int[] background, int border, boolean horizontal,
                                       boolean highlight, boolean rounded) {
        BufferedImage image = new BufferedImage(width, rows, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < width; x++) {
                boolean edge = x == 0 || y == 0 || x == width - 1 || y == rows - 1;
                double position = horizontal ? (double) x / Math.max(1, width - 1) : (double) y / (rows - 1);
                int color = PixelColor.mix(background[0], background[1], position);
                if (highlight && y == 1 && color >>> 24 != 0) {
                    color = PixelColor.mix(color, color | 0x00FFFFFF, 0.35);
                }
                if (edge && border != NONE) {
                    color = border;
                }
                boolean corner = (x == 0 || x == width - 1) && (y == 0 || y == rows - 1);
                image.setRGB(x, y, rounded && corner ? NONE : color);
            }
        }
        return image;
    }

    private static BufferedImage render(List<PixelFont.Letter> letters, BufferedImage icon, int[] background,
                                        int[] textColor, int border, int shadow, boolean horizontal,
                                        boolean highlight, boolean rounded, int padding, int spacing,
                                        int least) {
        int textWidth = textWidth(letters, spacing);
        int iconWidth = icon == null ? 0 : icon.getWidth() + (letters.isEmpty() ? 0 : 2);
        int natural = 2 + 2 * padding + iconWidth + textWidth;
        int width = Math.max(natural, least);
        int inset = (width - natural) / 2;
        BufferedImage image = frame(width, HEIGHT, background, border, horizontal, highlight, rounded);
        if (icon != null) {
            int top = (HEIGHT - icon.getHeight()) / 2;
            for (int y = 0; y < icon.getHeight(); y++) {
                for (int x = 0; x < icon.getWidth(); x++) {
                    int pixel = icon.getRGB(x, y);
                    if (pixel >>> 24 != 0) {
                        image.setRGB(inset + 1 + padding + x, top + y, pixel);
                    }
                }
            }
        }
        // shadow first, so no letter is covered by the shadow of its neighbour
        if (shadow != NONE) {
            text(image, letters, inset + 2 + padding + iconWidth, 3, spacing, new int[] {shadow, shadow}, false);
        }
        text(image, letters, inset + 1 + padding + iconWidth, 2, spacing, textColor, horizontal);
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
        if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) {
            return;
        }
        int under = image.getRGB(x, y);
        double alpha = (color >>> 24) / 255.0;
        int blended = under >>> 24 == 0 ? color : PixelColor.mix(under, color | 0xFF000000, alpha);
        image.setRGB(x, y, under >>> 24 == 0 ? blended : blended | under & 0xFF000000);
    }

    private static BufferedImage icon(MapReader reader, Path images, String name) {
        return icon(reader, images, name, MAX_ICON_WIDTH, MAX_ICON_HEIGHT);
    }

    private static BufferedImage icon(MapReader reader, Path images, String name, int maxWidth, int maxHeight) {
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
            Result<AssetImage> read = AssetImage.read("icon", bytes, maxWidth, maxHeight);
            if (!read.isAccepted()) {
                reader.report("icon", "dimensions", "expected a PNG of at most " + maxWidth + "x" + maxHeight);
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
