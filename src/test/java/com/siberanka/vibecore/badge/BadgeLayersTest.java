package com.siberanka.vibecore.badge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Result;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BadgeLayersTest {

    private static final int RED = 0xFFFF0000;
    private static final int BLUE = 0xFF0000FF;

    @TempDir
    Path dataFolder;

    private Result<Map<String, BadgeArt.Picture>> load(String style) throws IOException {
        Path file = dataFolder.resolve("badges/a.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "schema-version: 1\nstyle:\n" + style.indent(2), StandardCharsets.UTF_8);
        return BadgeArt.load(dataFolder);
    }

    private BufferedImage draw(String style) throws IOException {
        return load(style).orThrow().get("badge_a").image().decode();
    }

    /** A painting on an 8x8 canvas. */
    private BufferedImage paint(String... operations) throws IOException {
        StringBuilder ops = new StringBuilder("width: 8\nrows: 8\nlayers:\n  - type: painting\n    ops:\n");
        for (String operation : operations) {
            ops.append("      - ").append(operation).append('\n');
        }
        return draw(ops.toString());
    }

    private static int count(BufferedImage image, int color) {
        int found = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) == color) {
                    found++;
                }
            }
        }
        return found;
    }

    @Test
    void layersDrawInOrderWithVisibilityAndOpacity() throws IOException {
        BufferedImage image = draw("width: 6\nrows: 6\nlayers:\n"
                + "  - {type: frame, background: \"#ff0000\", border: none, rounded: false}\n"
                + "  - {type: painting, opacity: 0.5, ops: [{rect: [0, 0, 1, 1], color: \"#0000ff\"}]}\n"
                + "  - {type: painting, visible: false, ops: [{rect: [1, 1, 1, 1], color: \"#0000ff\"}]}\n"
                + "  - {type: painting, x: 2, y: 1, ops: [{rect: [0, 0, 1, 1], color: \"#0000ff\"}]}\n");
        assertEquals(6, image.getHeight());
        assertEquals(0xFF7F0080, image.getRGB(0, 0));
        assertEquals(RED, image.getRGB(1, 1), "hidden layer");
        assertEquals(BLUE, image.getRGB(2, 1), "offset layer");
    }

    @Test
    void textAndShadowLayersArePlacedAndSizeTheCanvas() throws IOException {
        BufferedImage image = draw("text: ii\npadding: 1\nlayers:\n  - {type: shadow, color: \"#0000ff\"}\n"
                + "  - {type: text, color: \"#ff0000\"}\n");
        assertEquals(11, image.getWidth());
        assertEquals(RED, image.getRGB(2, 2));
        assertEquals(BLUE, image.getRGB(3, 9));
    }

    @Test
    void shapesFillEraseAndEyedropper() throws IOException {
        assertEquals(8, count(paint("{line: [0, 0, 7, 7], color: \"#ff0000\"}"), RED));
        assertEquals(12, count(paint("{rect: [0, 0, 4, 4], color: \"#ff0000\"}"), RED));
        assertEquals(16, count(paint("{rect: [0, 0, 4, 4], color: \"#ff0000\", filled: true}"), RED));
        BufferedImage ring = paint("{ellipse: [0, 0, 8, 8], color: \"#ff0000\"}",
                "{fill: [4, 4], color: \"#0000ff\"}");
        assertEquals(RED, ring.getRGB(0, 4));
        assertEquals(BLUE, ring.getRGB(4, 4));
        assertEquals(0, ring.getRGB(0, 0), "outside the ellipse");
        BufferedImage copied = paint("{pencil: [[0, 0]], color: \"#ff0000\", brush: 2}",
                "{pencil: [[5, 5]], color: \"at:1,1\"}", "{erase: [[0, 0]]}");
        assertEquals(RED, copied.getRGB(5, 5));
        assertEquals(0, copied.getRGB(0, 0));
    }

    @Test
    void pixelPerfectDropsCornersAndMirrorRepeats() throws IOException {
        String path = "{pencil: [[0, 0], [1, 0], [1, 1], [2, 1]], color: \"#ff0000\"";
        assertEquals(4, count(paint(path + "}"), RED));
        assertEquals(3, count(paint(path + ", pixel-perfect: true}"), RED));
        BufferedImage mirrored = paint("{mirror: both}", "{pencil: [[1, 2]], color: \"#ff0000\"}");
        for (int[] at : new int[][] {{1, 2}, {6, 2}, {1, 5}, {6, 5}}) {
            assertEquals(RED, mirrored.getRGB(at[0], at[1]));
        }
        assertEquals(4, count(mirrored, RED));
    }

    @Test
    void selectionsLimitAndMovePixels() throws IOException {
        BufferedImage clipped = paint("{select: {rect: [0, 0, 2, 2]}}",
                "{rect: [0, 0, 8, 8], color: \"#ff0000\", filled: true}");
        assertEquals(4, count(clipped, RED));
        BufferedImage lasso = paint("{select: {polygon: [[0, 0], [3, 0], [0, 3]]}}",
                "{fill: [0, 0], color: \"#ff0000\"}");
        assertEquals(10, count(lasso, RED));
        BufferedImage moved = paint("{rect: [0, 0, 2, 2], color: \"#ff0000\", filled: true}",
                "{pencil: [[6, 6]], color: \"#0000ff\"}", "{select: {wand: [0, 0]}}", "{move: [3, 0]}",
                "{shade: selection, amount: -1}");
        assertEquals(0, moved.getRGB(0, 0));
        assertEquals(0xFF000000, moved.getRGB(3, 0));
        assertEquals(BLUE, moved.getRGB(6, 6), "outside the selection");
    }

    @Test
    void shadeLightensOnlyPaintedPixelsOnce() throws IOException {
        BufferedImage image = paint("{pencil: [[0, 0]], color: \"#808080\"}",
                "{shade: [[0, 0], [0, 0], [3, 3]], amount: 0.5}");
        assertEquals(0xFFC0C0C0, image.getRGB(0, 0));
        assertEquals(0, image.getRGB(3, 3));
    }

    @Test
    void widthSpacingHueAndCodepointApplyToTheClassicStyle() throws IOException {
        String base = "text: i\nbackground: \"#ff0000\"\nborder: none\nhighlight: false\nshadow: none\n";
        BufferedImage plain = draw(base);
        BadgeArt.Picture picture = load(base + "width: 20\nleft-spacing: 3\nhue: 120\ncodepoint: \"U+E900\"\n")
                .orThrow().get("badge_a");
        BufferedImage image = picture.image().decode();
        assertEquals(9, plain.getWidth());
        assertEquals(23, image.getWidth());
        assertEquals(0, image.getRGB(2, 5) >>> 24);
        assertEquals(0xFF00FF00, image.getRGB(4, 5), "red turned by 120 degrees is green");
        assertEquals(0xE900, picture.codepoint());
    }

    @Test
    void mistakesAreReportedNotDrawn() throws IOException {
        for (String style : List.of("layers: []\n", "layers: [{type: blob}]\n", "layers: [{type: frame}]\n",
                "width: 8\nlayers: [{type: painting, ops: [{line: [0, 0], color: red}]}]\n",
                "width: 8\nlayers: [{type: painting, ops: [{pencil: [[0, 0]], size: 2}]}]\n",
                "width: 8\nlayers: [{type: frame, colour: \"#fff\"}]\n",
                "width: 8\nlayers: [{type: frame, opacity: 2}]\n",
                "text: a\nrows: 12\n", "text: a\ncodepoint: \"U+0041\"\n", "text: a\nhue: 400\n")) {
            assertFalse(load(style).isAccepted(), style);
        }
        assertTrue(load("width: 8\nlayers: [{type: painting, ops: [{line: [0, 0], color: red}]}]\n")
                .problems().getFirst().detail().contains("operation 1"));
    }
    @Test
    void aPaintingThatAsksForTooMuchWorkIsRefusedQuickly() {
        // corners far apart make every outline segment long; checking each pixel against each of them took hours
        String corners = String.join(", ", java.util.Collections.nCopies(256, "[-512, -512], [512, 512]"));
        String brushed = "{pencil: [" + corners + "], brush: 8, color: \"#ff0000\"}";
        for (String operation : List.of("{select: {polygon: [" + corners + "]}}", brushed)) {
            String style = "width: 256\nrows: 32\nlayers:\n  - type: painting\n    ops:\n"
                    + ("      - " + operation + "\n").repeat(32);
            var loaded = org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10),
                    () -> load(style));
            assertFalse(loaded.isAccepted());
            assertTrue(loaded.problems().getFirst().detail().contains("too much"), loaded.problems().toString());
        }
    }
}
