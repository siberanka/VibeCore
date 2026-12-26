package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackHudTest {

    @TempDir
    Path folder;

    private static final String HUD = """
            schema-version: 1
            elements:
              health: {type: bar, source: health, anchor: bottom, x: -50, y: -30}
              level: {type: text, anchor: bottom, y: -38, text: "<data:level>"}
            """;

    private Map<String, String> build(String pack, String hud) throws IOException {
        Files.createDirectories(folder.resolve("assets"));
        Files.createDirectories(folder.resolve("huds"));
        Files.writeString(folder.resolve("assets/pack.yml"), "schema-version: 1\n" + pack);
        Files.writeString(folder.resolve("huds/a.yml"), hud);
        var source = PackSource.load(folder);
        assertTrue(source.isAccepted(), () -> source.problems().toString());
        var output = PackCompiler.compile(source.orThrow(), StableIdRegistry.glyphs("glyph:vibecore", 0xE200, 0xF8FF));
        assertTrue(output.isAccepted(), () -> output.problems().toString());
        Map<String, String> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(output.orThrow().zip()))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    @Test
    void elementsBringGlyphsSpacesFontsShaderAndAnInvisibleCarrier() throws IOException {
        Map<String, String> files = build("", HUD);
        assertTrue(files.containsKey("assets/minecraft/shaders/core/rendertype_text.vsh"));
        assertFalse(files.get("assets/minecraft/shaders/core/rendertype_text.vsh").contains("\n#define HIDE_LEVEL"));
        assertTrue(files.containsKey("assets/minecraft/textures/gui/sprites/boss_bar/white_background.png"));
        assertTrue(files.keySet().stream().anyMatch(name -> name.startsWith("assets/vibecore/font/hud_text_n")));
        assertTrue(files.get("assets/vibecore/font/glyphs.json").contains("\"space\""));
        assertFalse(files.containsKey("assets/minecraft/textures/gui/sprites/hud/heart/full.png"));
    }

    @Test
    void hidesOnlyPartsThatABarReplaces() throws IOException {
        Map<String, String> files = build(
                "hud:\n  anchoring: fixed\n  hide-vanilla: [health, food]\n  crosshair: dot\n", HUD);
        assertTrue(files.containsKey("assets/minecraft/textures/gui/sprites/hud/heart/full.png"));
        assertTrue(files.containsKey("assets/minecraft/textures/gui/sprites/hud/heart/container.png"));
        assertFalse(files.containsKey("assets/minecraft/textures/gui/sprites/hud/food_full.png"));
        assertTrue(files.containsKey("assets/minecraft/textures/gui/sprites/hud/crosshair.png"));
        assertFalse(files.containsKey("assets/minecraft/shaders/core/rendertype_text.vsh"));
    }

    @Test
    void aPackWithoutElementsIsBuiltAsBefore() throws IOException {
        Map<String, String> files = build("hud:\n  hide-vanilla: [health]\n",
                "schema-version: 1\nactionbar: hi\n");
        assertEquals(java.util.List.of("pack.mcmeta", "vibecore-mapping.txt"), java.util.List.copyOf(files.keySet()));
    }
}
