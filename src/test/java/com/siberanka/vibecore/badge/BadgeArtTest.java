package com.siberanka.vibecore.badge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.pack.PackCompiler;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import com.siberanka.vibecore.project.Identifier;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BadgeArtTest {

    @TempDir
    Path dataFolder;

    private void badge(String name, String yaml) throws IOException {
        Path file = dataFolder.resolve("badges").resolve(name + ".yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, yaml, StandardCharsets.UTF_8);
    }

    @Test
    void everyFontCharacterHasSevenRowsOfOneWidth() {
        "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 !?.,:-+_/*#&()[]'%=<>★♦♥✔ÇŞĞİÖÜçşğöü".codePoints().forEach(code -> {
            PixelFont.Letter letter = PixelFont.letter(code).orElseThrow(() -> new AssertionError("" + code));
            assertEquals(PixelFont.HEIGHT, letter.rows().length, Character.toString(code));
            for (String row : letter.rows()) {
                assertTrue(row.length() == letter.width() && row.matches("[#.]+"), Character.toString(code));
            }
        });
    }

    @Test
    void styleDrawsAFramedPictureWithItsColours() throws IOException {
        badge("vip", "schema-version: 1\nstyle: {text: ii, background: \"#112233\", border: \"#ff0000\", "
                + "text-color: \"#00ff00\", shadow: none, highlight: false, padding: 1}\n");
        BadgeArt.Picture picture = BadgeArt.load(dataFolder).orThrow().get("badge_vip");
        BufferedImage image = picture.image().decode();
        // border + padding + I (3) + spacing + I (3) + padding + border
        assertEquals(11, image.getWidth());
        assertEquals(BadgeArt.HEIGHT, image.getHeight());
        assertEquals(9, picture.ascent());
        assertEquals(0, image.getRGB(0, 0) >>> 24, "rounded corner");
        assertEquals(0xFFFF0000, image.getRGB(5, 0));
        assertEquals(0xFF00FF00, image.getRGB(2, 2), "top left of the first letter");
        assertEquals(0xFF112233, image.getRGB(2, 5));
    }

    @Test
    void turkishLettersGetTheirMarks() throws IOException {
        badge("a", "schema-version: 1\nstyle: {text: I, shadow: none, highlight: false}\n");
        badge("b", "schema-version: 1\nstyle: {text: İ, shadow: none, highlight: false}\n");
        var pictures = BadgeArt.load(dataFolder).orThrow();
        BufferedImage plain = pictures.get("badge_a").image().decode();
        BufferedImage dotted = pictures.get("badge_b").image().decode();
        assertEquals(plain.getWidth(), dotted.getWidth());
        assertNotEquals(plain.getRGB(4, 1), dotted.getRGB(4, 1), "the dot sits above the letter");
    }

    @Test
    void stylesBecomePackGlyphsAndBadges() throws IOException {
        badge("team/admin", "schema-version: 1\nname: Admin\nstyle: {text: ADMIN, preset: ruby}\n");
        // without the editor or a hub theme, as on an upgraded install, badges add nothing but themselves
        assertEquals(Set.of("badge_team_admin"), PackSource.load(dataFolder).orThrow().glyphs().keySet());
        Files.writeString(dataFolder.resolve("config.yml"), "modules:\n  editor: true\n");
        PackSource source = PackSource.load(dataFolder).orThrow();
        // the pixel characters come with drawn badges, for the editor preview
        assertEquals(Set.of("badge_team_admin", PackSource.PIXEL, PackSource.HALF_TOP,
                PackSource.HALF_BOTTOM), source.glyphs().keySet());
        var pack = PackCompiler.compile(source, StableIdRegistry.glyphs("glyph:vibecore", 0xE200, 0xF8FF)).orThrow();
        assertTrue(pack.glyphs().containsKey("badge_team_admin"));
        BadgeCatalog catalog = BadgeCatalog.load(dataFolder, source.glyphs().keySet()).orThrow();
        assertEquals("badge_team_admin",
                catalog.badge(Identifier.parse("t", "team/admin").orThrow()).orElseThrow().glyph());
    }

    @Test
    void bundledBadgesDraw() throws IOException {
        for (String name : List.of("vip", "mvp", "staff")) {
            try (InputStream stream = getClass().getClassLoader().getResourceAsStream("badges/" + name + ".yml")) {
                badge(name, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertEquals(3, BadgeArt.load(dataFolder).orThrow().size());
    }

    @Test
    void mistakesAreNamed() throws IOException {
        badge("a", "schema-version: 1\nstyle: {text: \"a€\", preset: nothing, background: blue, size: 2}\n");
        badge("b", "schema-version: 1\nstyle: {preset: gold}\n");
        badge("c", "schema-version: 1\nstyle: {text: X, icon: ../../config.yml}\n");
        List<String> codes = BadgeArt.load(dataFolder).problems().stream().map(Problem::code).toList();
        assertTrue(codes.containsAll(List.of("character", "format", "unknown-key", "missing")), codes.toString());
        assertTrue(BadgeArt.load(dataFolder).problems().stream().anyMatch(p -> p.path().startsWith("badges/c.yml")));
    }
}
