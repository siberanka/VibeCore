package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryCoverageTest {

    @TempDir
    Path data;

    private void write(String name, String text) throws IOException {
        Path file = data.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private String read(String name) throws IOException {
        return Files.readString(data.resolve(name));
    }

    /** A history that grows its coverage must not treat what old revisions never held as deleted. */
    @Test
    void revertingToAnOlderRevisionLeavesFilesItDidNotCover() throws IOException {
        DesignHistory narrow = new DesignHistory(data, "data/h", Coverage.PACK);
        write("badges/vip.yml", "old");
        narrow.record(narrow.capture());

        DesignHistory wide = new DesignHistory(data, "data/h", Coverage.DESIGN);
        write("menus/shop.yml", "menu");
        write("variables.yml", "variables: []");
        write("badges/vip.yml", "new");
        write("badges/extra.yml", "extra");
        wide.record(wide.capture());

        assertEquals(1, wide.revert(1).orElseThrow());

        assertEquals("old", read("badges/vip.yml"));
        assertTrue(Files.notExists(data.resolve("badges/extra.yml")), "covered files missing from it are removed");
        assertEquals("menu", read("menus/shop.yml"));
        assertEquals("variables: []", read("variables.yml"));
    }

    @Test
    void aWiderRevisionRemovesFilesItCoveredAndDidNotHold() throws IOException {
        DesignHistory wide = new DesignHistory(data, "data/h", Coverage.DESIGN);
        write("menus/a.yml", "a");
        wide.record(wide.capture());
        write("menus/b.yml", "b");
        wide.record(wide.capture());

        wide.undo();

        assertEquals(List.of("menus/a.yml"), List.copyOf(wide.files().keySet()));
        wide.redo();
        assertEquals("b", read("menus/b.yml"));
    }

    @Test
    void aRevisionCannotWriteOutsideWhatItCovers() throws IOException {
        write("config.yml", "keep");
        Path folder = Files.createDirectories(data.resolve("data/h"));
        try (OutputStream out = Files.newOutputStream(folder.resolve("1.zip"));
             ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("config.yml"));
            zip.write("changed".getBytes(StandardCharsets.UTF_8));
        }

        DesignHistory wide = new DesignHistory(data, "data/h", Coverage.DESIGN);

        assertThrows(IOException.class, () -> wide.revert(1));
        assertEquals("keep", read("config.yml"));
    }
}
