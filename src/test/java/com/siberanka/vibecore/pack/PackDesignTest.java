package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import com.siberanka.vibecore.project.Identifier;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackDesignTest {

    @TempDir
    Path dataFolder;

    private void write(String name, byte[] content) throws IOException {
        Path file = dataFolder.resolve(name);
        Files.createDirectories(file.getParent());
        Files.write(file, content);
    }

    private void write(String name, String content) throws IOException {
        write(name, content.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] png(int size) throws IOException {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFFFF0000);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private void source(String extra) throws IOException {
        write("assets/images/coin.png", png(8));
        write("assets/pack.yml", "schema-version: 1\nglyphs:\n  coin: {image: coin.png}\n" + extra);
    }

    private void pack(String name, Map<String, String> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (var entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        write("assets/packs/" + name, out.toByteArray());
    }

    private static String font(int code) {
        return "{\"providers\":[{\"type\":\"bitmap\",\"file\":\"other:a.png\",\"ascent\":7,\"height\":8,"
                + "\"chars\":[\"" + Character.toString(code) + "\"]}]}";
    }

    private Result<PackCompiler.Output> build(StableIdRegistry registry) {
        PackSource source = PackSource.load(dataFolder).orThrow();
        Result<List<PackImports.Imported>> imports = PackImports.read(dataFolder, source.merges());
        return imports.isAccepted() ? PackCompiler.compile(source, registry, imports.orThrow())
                : Result.rejected(imports.problems());
    }

    private static StableIdRegistry registry() {
        return StableIdRegistry.glyphs("glyph:vibecore", 0xE000, 0xF8FF);
    }

    private static Map<String, String> entries(byte[] zip) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                entries.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return entries;
    }

    @Test
    void aFixedCodepointIsHonouredAndReservedFromOthers() throws IOException {
        write("assets/images/coin.png", png(8));
        write("assets/pack.yml", "schema-version: 1\nglyphs:\n  aaa: {image: coin.png}\n"
                + "  zzz: {image: coin.png, codepoint: \"U+E000\", source: \"Own work\"}\n");
        StableIdRegistry registry = registry();
        PackCompiler.Output pack = build(registry).orThrow();
        assertEquals(0xE000, pack.glyphs().get("zzz"));
        assertEquals(0xE001, pack.glyphs().get("aaa"));
        assertTrue(entries(pack.zip()).get("vibecore-mapping.txt").contains("Own work"));
        write("assets/pack.yml", "schema-version: 1\nglyphs:\n  aaa: {image: coin.png}\n"
                + "  zzz: {image: coin.png, codepoint: \"U+E001\"}\n");
        assertFalse(build(registry).isAccepted(), "aaa owns U+E001");
    }

    @Test
    void importedFontsAreAppendedAndNewGlyphsAvoidTheirCharacters() throws IOException {
        source("default-font: true\nmerge:\n  - {file: other.zip, license: \"CC0\"}\n");
        pack("other.zip", Map.of("pack.mcmeta", "{\"pack\":{\"pack_format\":46,\"description\":\"x\"}}",
                "assets/minecraft/font/default.json", font(0xE000), "assets/other/textures/font/a.png", "a",
                "LICENSE.txt", "licence text", "../escape", "no"));
        PackCompiler.Output pack = build(registry()).orThrow();
        Map<String, String> files = entries(pack.zip());
        assertEquals(0xE001, pack.glyphs().get("coin"));
        String font = files.get("assets/minecraft/font/default.json");
        assertTrue(font.indexOf("vibecore:font/coin.png") < font.indexOf("other:a.png"), font);
        assertEquals("licence text", files.get("licenses/other/LICENSE.txt"));
        assertTrue(files.get("vibecore-mapping.txt").contains("licence: CC0"));
        assertFalse(files.containsKey("../escape"));
        assertArrayEquals(pack.zip(), build(registry()).orThrow().zip(), "deterministic");
    }

    @Test
    void aConflictRejectsTheBuildUnlessTheEarlierFileShouldWin() throws IOException {
        pack("one.zip", Map.of("assets/a/textures/x.png", "one"));
        pack("two.zip", Map.of("assets/a/textures/x.png", "two"));
        source("merge: [{file: one.zip}, {file: two.zip}]\n");
        Result<PackCompiler.Output> rejected = build(registry());
        assertEquals("conflict", rejected.problems().getFirst().code());
        source("merge: [{file: one.zip}, {file: two.zip}]\nmerge-conflicts: keep-first\n");
        PackCompiler.Output pack = build(registry()).orThrow();
        assertEquals("one", entries(pack.zip()).get("assets/a/textures/x.png"));
        assertEquals(1, pack.conflicts().size());
    }

    @Test
    void aCharacterAlreadyGivenToAGlyphIsAConflict() throws IOException {
        source("default-font: true\n");
        StableIdRegistry registry = registry();
        build(registry).orThrow();
        pack("other.zip", Map.of("assets/minecraft/font/default.json", font(0xE000)));
        source("default-font: true\nmerge: [{file: other.zip}]\n");
        assertFalse(build(registry).isAccepted());
    }

    @Test
    void packsThatCannotBeMergedAreRefused() throws IOException {
        source("merge: [{file: missing.zip}]\n");
        assertFalse(build(registry()).isAccepted());
        pack("flat.zip", Map.of("readme.txt", "x"));
        source("merge: [{file: flat.zip}]\n");
        assertFalse(build(registry()).isAccepted());
        pack("layered.zip", Map.of("assets/a/textures/x.png", "x", "pack.mcmeta", "{\"overlays\":{}}"));
        source("merge: [{file: layered.zip}]\n");
        assertFalse(build(registry()).isAccepted());
        source("merge: [{file: ../pack.yml}]\n");
        assertFalse(PackSource.load(dataFolder).isAccepted());
    }

    @Test
    void theSlotHighlightReplacesTheInventorySpritesOnlyWhenSet() throws IOException {
        String sprite = "assets/minecraft/textures/gui/sprites/container/slot_highlight_back.png";
        source("");
        assertFalse(entries(build(registry()).orThrow().zip()).containsKey(sprite));
        source("slot-highlight: \"#00ff0080\"\n");
        Map<String, String> files = entries(build(registry()).orThrow().zip());
        assertTrue(files.containsKey(sprite) && files.containsKey(sprite + ".mcmeta"));
        source("slot-highlight: {back: coin.png}\n");
        assertFalse(PackSource.load(dataFolder).isAccepted());
    }

    @Test
    void designHistoryUndoesRedoesAndKeepsUnbuiltEdits() throws IOException {
        DesignHistory history = new DesignHistory(dataFolder);
        write("badges/a.yml", "one");
        assertEquals(1, history.record(history.capture()).orElseThrow());
        assertTrue(history.record(history.capture()).isEmpty(), "unchanged");
        write("badges/a.yml", "two");
        write("assets/images/new.png", png(8));
        history.record(history.capture());
        assertEquals(1, history.undo().orElseThrow());
        assertEquals("one", Files.readString(dataFolder.resolve("badges/a.yml")));
        assertFalse(Files.exists(dataFolder.resolve("assets/images/new.png")));
        assertEquals(2, history.redo().orElseThrow());
        assertTrue(Files.exists(dataFolder.resolve("assets/images/new.png")));

        write("badges/a.yml", "three, never built");
        assertEquals(1, history.revert(1).orElseThrow());
        assertEquals("one", Files.readString(dataFolder.resolve("badges/a.yml")));
        assertEquals(3, history.revisions().size());
        assertEquals(3, history.revert(3).orElseThrow());
        assertEquals("three, never built", Files.readString(dataFolder.resolve("badges/a.yml")));
        assertTrue(history.redo().isEmpty());
        history.undo();
        write("badges/a.yml", "four");
        history.record(history.capture());
        assertEquals(List.of(3, 2, 1), history.revisions().stream().map(DesignHistory.Revision::number).toList());
        assertTrue(history.revert(9).isEmpty());
    }
}
