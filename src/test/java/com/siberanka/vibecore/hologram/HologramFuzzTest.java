package com.siberanka.vibecore.hologram;

import com.siberanka.vibecore.fuzz.Mutator;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(value = 5, unit = TimeUnit.MINUTES)
class HologramFuzzTest {

    @Test
    void damagedDesignsAndPlacements(@TempDir Path folder) throws IOException {
        Path designs = Files.createDirectories(folder.resolve("holograms"));
        String placements = "vibecore-holograms 1\nnext 2\nplacement h1 vibecore:a " + UUID.randomUUID()
                + " 1.0 2.0 3.0\n";
        Mutator mutator = new Mutator(20261223L);
        for (String name : new String[] {"example", "keyframes", "media"}) {
            String seed;
            try (InputStream in = getClass().getResourceAsStream("/holograms/" + name + ".yml")) {
                seed = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            for (int round = 0; round < Mutator.rounds(400); round++) {
                Files.write(designs.resolve("fuzz.yml"), mutator.text(seed).getBytes(StandardCharsets.UTF_8));
                HologramCatalog.load(folder, Map.of(), key -> true, data -> true);
                HologramPlacements.deserialize(mutator.text(placements));
            }
        }
    }
}
