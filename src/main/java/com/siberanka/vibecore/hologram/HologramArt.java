package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.pack.AnimatedImage;
import com.siberanka.vibecore.pack.AssetImage;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.pack.QrCode;
import com.siberanka.vibecore.project.DefinitionFiles;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The pack characters holograms need: every image and QR code named in {@code holograms/} becomes one
 * character per frame. An animated image then costs one text display and one small text change per frame,
 * instead of thousands of coloured cells.
 */
public final class HologramArt {

    /** Largest side of a picture as it is put in the pack. */
    public static final int MAX_SIZE = 128;
    static final int DEFAULT_WIDTH = 64;
    /** Pixels of all frames of one animation after scaling. */
    public static final int MAX_PIXELS = 512 * 1024;
    public static final int MAX_TOTAL_FRAMES = 256;
    public static final int MAX_TOTAL_PIXELS = 2 * 1024 * 1024;

    /** The pictures of one image or QR code: a glyph per frame. */
    record Art(List<String> glyphs, List<Integer> millis, int width, int height, List<BufferedImage> images) {
    }

    private HologramArt() {
    }

    /** @param width the width in the pack, or 0 for the default */
    static Result<Art> image(Path images, String file, int width, String path) {
        Result<AnimatedImage> loaded = AnimatedImage.load(images, file, path);
        if (!loaded.isAccepted()) {
            return Result.rejected(loaded.problems());
        }
        AnimatedImage source = loaded.orThrow();
        int wanted = width > 0 ? width : Math.min(source.width(), DEFAULT_WIDTH);
        int height = Math.max(1, Math.round((float) source.height() * wanted / source.width()));
        if (wanted > MAX_SIZE || height > MAX_SIZE) {
            return Result.rejected(path, "dimensions", wanted + "x" + height + " is larger than " + MAX_SIZE
                    + "x" + MAX_SIZE + "; set a smaller width");
        }
        if ((long) wanted * height * source.frames().size() > MAX_PIXELS) {
            return Result.rejected(path, "pixels", "all frames together have more than " + MAX_PIXELS
                    + " pixels; set a smaller width or use fewer frames");
        }
        AnimatedImage scaled = source.scaled(wanted);
        String id = "holo_" + hash(file + "|" + wanted);
        List<String> glyphs = new ArrayList<>();
        for (int frame = 0; frame < scaled.frames().size(); frame++) {
            glyphs.add(scaled.frames().size() == 1 ? id : id + "_" + frame);
        }
        return Result.accepted(new Art(glyphs, scaled.millis(), wanted, height, scaled.frames()));
    }

    /** A QR code shown {@code pixels} font pixels per module. */
    static Art qr(String text, int pixels) {
        BufferedImage image = QrCode.image(text);
        return new Art(List.of("qr_" + hash(text + "|" + pixels)), List.of(AnimatedImage.MIN_MILLIS),
                image.getWidth() * pixels, image.getHeight() * pixels, List.of(image));
    }

    private static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 6);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** The result of looking through the hologram files. */
    public record Glyphs(Map<String, PackSource.Glyph> glyphs, boolean faces) {
    }

    /**
     * The glyphs of the hologram files of a data folder. Other faults of those files are left to the hologram
     * module; a picture that cannot be used is reported.
     */
    public static Result<Glyphs> load(Path dataFolder) {
        List<Problem> problems = new ArrayList<>();
        Map<String, PackSource.Glyph> glyphs = new TreeMap<>();
        boolean[] faces = {false};
        long[] pixels = {0};
        Path images = dataFolder.resolve("assets").resolve("images");
        var files = DefinitionFiles.read(dataFolder.resolve("holograms"), "holograms", new ArrayList<>());
        for (var file : files.entrySet()) {
            if (!(file.getValue().get("slides") instanceof List<?> slides)) {
                continue;
            }
            for (Object slide : slides) {
                if (!(slide instanceof Map<?, ?> section)) {
                    continue;
                }
                for (String list : new String[] {"lines", "elements"}) {
                    if (!(section.get(list) instanceof List<?> entries)) {
                        continue;
                    }
                    for (Object entry : entries) {
                        if (!(entry instanceof Map<?, ?> content)) {
                            continue;
                        }
                        faces[0] |= content.containsKey("face");
                        add(images, content, "holograms/" + file.getKey().path() + ".yml", glyphs, pixels,
                                problems);
                    }
                }
            }
        }
        if (glyphs.size() > MAX_TOTAL_FRAMES || pixels[0] > MAX_TOTAL_PIXELS) {
            problems.add(new Problem("holograms", "size-limit", "all hologram images together may have at most "
                    + MAX_TOTAL_FRAMES + " frames and " + MAX_TOTAL_PIXELS + " pixels"));
        }
        return problems.isEmpty() ? Result.accepted(new Glyphs(glyphs, faces[0])) : Result.rejected(problems);
    }

    private static void add(Path images, Map<?, ?> content, String file, Map<String, PackSource.Glyph> glyphs,
                            long[] pixels, List<Problem> problems) {
        Art art = null;
        if (content.get("image") instanceof Map<?, ?> image && image.get("file") instanceof String name) {
            int width = image.get("width") instanceof Integer number && number > 0 ? number : 0;
            Result<Art> loaded = image(images, name, width, file + ": image " + name);
            if (loaded.isAccepted()) {
                art = loaded.orThrow();
            } else {
                problems.addAll(loaded.problems());
            }
        } else if (content.get("qr") instanceof Map<?, ?> qr && qr.get("text") instanceof String text
                && QrCode.fits(text)) {
            int size = qr.get("module-pixels") instanceof Integer number && number >= 1 && number <= 4 ? number : 2;
            art = qr(text, size);
        }
        if (art == null) {
            return;
        }
        for (int frame = 0; frame < art.glyphs().size(); frame++) {
            String id = art.glyphs().get(frame);
            if (glyphs.containsKey(id)) {
                continue;
            }
            var encoded = AssetImage.of(file, art.images().get(frame));
            if (!encoded.isAccepted()) {
                problems.addAll(encoded.problems());
                return;
            }
            pixels[0] += (long) encoded.orThrow().width() * encoded.orThrow().height();
            // an ascent of the height less three puts the bottom of the picture on the display's position
            glyphs.put(id, new PackSource.Glyph(id, encoded.orThrow(), art.height(), art.height() - 3));
        }
    }
}
