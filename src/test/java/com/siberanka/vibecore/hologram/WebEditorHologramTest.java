package com.siberanka.vibecore.hologram;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.editor.WebEditorPageTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WebEditorHologramTest {

    @Test
    void aCanvasMadeInTheEditorLoads(@TempDir Path data) throws Exception {
        Files.createDirectories(data.resolve("holograms"));
        Files.write(data.resolve("holograms/webmade.yml"),
                WebEditorPageTest.fixture("webmade.vc1").get("holograms/webmade.yml"));
        var loaded = HologramCatalog.load(data, Map.of(), material -> true, block -> true);
        assertTrue(loaded.isAccepted(), () -> loaded.problems().toString());
    }
}
