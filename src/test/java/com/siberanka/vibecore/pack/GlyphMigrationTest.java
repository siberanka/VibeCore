package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import com.siberanka.vibecore.project.Identifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GlyphMigrationTest {

    @TempDir
    Path folder;

    private static final String COIN = Character.toString(0xE000);
    private static final String OTHER = Character.toString(0xE050);

    private static Identifier id(String name) {
        return new Identifier("vibecore", "glyph/" + name);
    }

    /** coin at E000, gone released at E001, a pinned glyph at E900 that keeps its character. */
    private StableIdRegistry oldRegistry() {
        var registry = StableIdRegistry.glyphs("glyph:vibecore", 0xE000, 0xF8FF);
        registry.allocate(id("coin")).orThrow();
        registry.allocate(id("gone")).orThrow();
        registry.release(id("gone"));
        registry.claim(id("kept"), 0xE900).orThrow();
        registry.reserve(0xE050).orThrow();
        registry.reserve(0xE200).orThrow();
        return registry;
    }

    private void write(String name, String text) throws IOException {
        AtomicFiles.writeString(folder.resolve(name), text);
    }

    private String read(String name) throws IOException {
        return Files.readString(folder.resolve(name));
    }

    private static String variable(String value) {
        return "player 00000000-0000-0000-0000-000000000001 vibecore:nick text "
                + Base64.getEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private void install() throws IOException {
        write("data/glyphs.txt", oldRegistry().serialize());
        write("menus/a.yml", "title: '" + COIN + OTHER + "'\nname: \"\\ue000 \\U0000E000 \\uE050\"\n");
        write("assets/pack.yml", "glyphs:\n  coin: {image: coin.png, codepoint: \"U+E000\"}\n"
                + "  other: {image: coin.png, codepoint: \"U+E050\"}\n");
        write("data/variables.txt", "vibecore-variables 1\n" + variable("hi " + COIN) + "\n");
        AtomicFiles.write(folder.resolve("assets/images/coin.png"), new byte[] {1, 2, 3});
        new DesignHistory(folder).record(new DesignHistory(folder).capture());
    }

    @Test
    void movesCharactersKeepingIdsTombstonesAndWhatIsNotOurs() throws IOException {
        install();
        String oldText = read("data/glyphs.txt");
        String oldMenu = read("menus/a.yml");

        var summary = GlyphMigration.run(folder).orElseThrow();
        assertEquals(new GlyphMigration.Summary(2, 4), summary);
        var registry = StableIdRegistry.deserialize(read("data/glyphs.txt")).orThrow();
        assertEquals(0xE200, registry.first());
        // E200 is reserved for another pack, so the first free character is E201
        assertEquals(0xE201, registry.lookup(id("coin")).orElseThrow());
        assertEquals(0xE900, registry.lookup(id("kept")).orElseThrow());
        assertEquals(1, registry.tombstoneCount());
        assertEquals(0xE202, registry.allocate(id("gone")).orThrow());

        String coin = Character.toString(0xE201);
        assertEquals("title: '" + coin + OTHER + "'\nname: \"\\uE201 \\U0000E201 \\uE050\"\n", read("menus/a.yml"));
        assertTrue(read("assets/pack.yml").contains("U+E201") && read("assets/pack.yml").contains("U+E050"));
        assertTrue(read("data/variables.txt").contains(variable("hi " + coin)));
        assertEquals(oldText, read("data/glyphs.txt.before-e200"));
        assertEquals(oldMenu, read("data/backup-e200/menus/a.yml"));
        assertTrue(read("data/glyph-migration-e200.txt").contains("U+E000 U+E201 vibecore:glyph/coin"));
        // the history holds the new characters, so going back cannot bring the old ones
        var history = new DesignHistory(folder);
        assertTrue(history.record(history.capture()).isEmpty());

        assertTrue(GlyphMigration.run(folder).isEmpty(), "a second start changes nothing");
        assertEquals(oldMenu, read("data/backup-e200/menus/a.yml"));
    }

    @Test
    void anInterruptedRunLeavesTheOldRegistryUsableAndCanBeRepeated() throws IOException {
        install();
        String oldText = read("data/glyphs.txt");
        String oldMenu = read("menus/a.yml");
        assertThrows(IOException.class, () -> GlyphMigration.run(folder, (target, content) -> {
            if (target.getFileName().toString().equals("glyphs.txt")) {
                throw new IOException("disk full");
            }
            AtomicFiles.write(target, content);
        }));
        assertEquals(oldText, read("data/glyphs.txt"));
        assertTrue(StableIdRegistry.deserialize(read("data/glyphs.txt")).isAccepted());

        var summary = GlyphMigration.run(folder).orElseThrow();
        assertEquals(2, summary.characters());
        assertEquals(0, summary.files(), "already updated");
        assertEquals("title: '" + Character.toString(0xE201) + OTHER + "'\n",
                read("menus/a.yml").lines().findFirst().orElseThrow() + "\n");
        assertEquals(oldMenu, read("data/backup-e200/menus/a.yml"));
    }

    @Test
    void aRegistryOverOrdinaryCharactersIsNotAppliedToTheFiles() throws IOException {
        // the factory refuses such a range, a file edited by hand can still say it
        String damaged = oldRegistry().serialize().replaceFirst(" 57344 ", " 0 ").replaceFirst("57344 vibecore", "97 vibecore");
        assertTrue(StableIdRegistry.deserialize(damaged).isAccepted(), damaged);
        write("data/glyphs.txt", damaged);
        write("menus/a.yml", "title: 'a banana'\n");
        assertThrows(IOException.class, () -> GlyphMigration.run(folder));
        assertEquals("title: 'a banana'\n", read("menus/a.yml"));
        assertEquals(damaged, read("data/glyphs.txt"));
    }

    @Test
    void charactersPinnedInFilesButNeverBuiltDoNotCollide() throws IOException {
        var registry = StableIdRegistry.glyphs("glyph:vibecore", 0xE000, 0xF8FF);
        registry.allocate(id("coin")).orThrow();
        registry.allocate(id("gem")).orThrow();
        write("data/glyphs.txt", registry.serialize());
        // neither was built: one sits where coin would move, one is below the new range
        write("assets/pack.yml", "glyphs:\n  later: {image: a.png, codepoint: \"U+E200\"}\n");
        write("badges/new.yml", "codepoint: \"U+E100\"\n");

        assertThrows(IOException.class, () -> GlyphMigration.run(folder, (target, content) -> {
            if (target.getFileName().toString().equals("glyphs.txt")) {
                throw new IOException("disk full");
            }
            AtomicFiles.write(target, content);
        }));
        String badge = read("badges/new.yml");
        GlyphMigration.run(folder).orElseThrow();

        var moved = StableIdRegistry.deserialize(read("data/glyphs.txt")).orThrow();
        assertEquals(0xE201, moved.lookup(id("coin")).orElseThrow());
        assertEquals(0xE202, moved.lookup(id("gem")).orElseThrow());
        assertTrue(moved.claim(id("later"), 0xE200).isAccepted());
        assertEquals("codepoint: \"U+E203\"\n", read("badges/new.yml"));
        assertEquals(badge, read("badges/new.yml"), "a repeated run plans the same moves");
        assertTrue(read("data/glyph-migration-e200.txt").contains("U+E100 U+E203 released or only pinned"));
    }

    @Test
    void doesNothingForAFreshOrUnreadableRegistry() throws IOException {
        assertTrue(GlyphMigration.run(folder).isEmpty());
        write("data/glyphs.txt", "broken");
        assertTrue(GlyphMigration.run(folder).isEmpty());
        assertEquals("broken", read("data/glyphs.txt"));
    }
}
