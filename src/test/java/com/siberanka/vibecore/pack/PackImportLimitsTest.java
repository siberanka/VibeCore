package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Third-party packs are untrusted input. */
class PackImportLimitsTest {

    private static final String FONT = "assets/minecraft/font/default.json";

    @TempDir
    Path data;

    private Path pack(String name) throws IOException {
        Path folder = data.resolve("assets").resolve("packs");
        Files.createDirectories(folder);
        return folder.resolve(name);
    }

    private static void entry(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    private boolean accepted() {
        return PackImports.read(data, List.of(new PackSource.Merge("a.zip", ""))).isAccepted();
    }

    @Test
    void entriesThatAreNotKeptStillCountAgainstTheUnpackedLimit() throws IOException {
        byte[] zeros = new byte[1024 * 1024];
        try (OutputStream out = Files.newOutputStream(pack("a.zip")); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("ignored.bin"));
            for (int megabyte = 0; megabyte < 140; megabyte++) {
                zip.write(zeros);
            }
            zip.closeEntry();
            entry(zip, "assets/minecraft/textures/a.png", new byte[1]);
        }
        assertFalse(accepted());
    }

    @Test
    void theNumberOfEntriesIsBoundedEvenWhenTheyAreNotKept() throws IOException {
        try (OutputStream out = Files.newOutputStream(pack("a.zip")); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int index = 0; index < 20_000; index++) {
                entry(zip, "ignored/" + index, new byte[0]);
            }
            entry(zip, "assets/minecraft/textures/a.png", new byte[1]);
        }
        assertFalse(accepted());
    }

    private static List<Problem> merge(String json) {
        List<Problem> problems = new ArrayList<>();
        PackImports.Imported imported = new PackImports.Imported("a.zip", "", "",
                Map.of(FONT, json.getBytes(StandardCharsets.UTF_8)));
        PackMerge.foreignCodes(List.of(imported), problems);
        Map<String, byte[]> files = new TreeMap<>();
        files.put(FONT, "{\"providers\":[]}".getBytes(StandardCharsets.UTF_8));
        PackMerge.merge(files, List.of(imported), problems);
        return problems;
    }

    @Test
    void deeplyNestedFontsAreRejectedWithoutExhaustingTheStack() {
        String nested = "[".repeat(200_000) + "]".repeat(200_000);
        assertFalse(merge("{\"providers\":[" + nested + "]}").isEmpty());
    }

    @Test
    void oversizedFontsAreRejected() {
        assertFalse(merge("{\"providers\":[" + "1,".repeat(3_000_000) + "1]}").isEmpty());
    }

    @Test
    void ordinaryFontsWithBracketsInTextStillMerge() {
        assertTrue(merge("{\"providers\":[{\"type\":\"bitmap\",\"chars\":[\"" + "[{".repeat(100)
                + "\\\"\"]}]}").isEmpty());
    }
}
