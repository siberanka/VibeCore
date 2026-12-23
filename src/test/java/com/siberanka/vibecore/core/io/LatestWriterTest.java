package com.siberanka.vibecore.core.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LatestWriterTest {

    @Test
    void aSlowOlderWriteDoesNotReplaceANewerOne(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("data.txt");
        LatestWriter writer = new LatestWriter(file);
        long older = writer.stamp();
        long newer = writer.stamp();
        assertTrue(writer.behind());
        writer.write(newer, "newer");
        writer.write(older, "older");
        assertEquals("newer", Files.readString(file));
        assertFalse(writer.behind());
    }
}
