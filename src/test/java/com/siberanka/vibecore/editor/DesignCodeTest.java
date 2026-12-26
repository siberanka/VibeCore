package com.siberanka.vibecore.editor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.fuzz.Mutator;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesignCodeTest {

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }

    private static String container(String body) throws IOException {
        return DesignCode.pack(bytes("VCFILES 1\n" + body));
    }

    private static void refused(String code) {
        assertThrows(DesignCode.Refused.class, () -> DesignCode.decode(code), code.length() > 200 ? "long" : code);
    }

    @Test
    void roundTripsFiles() throws Exception {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("menus/shop/page-2.yml", bytes("schema-version: 1\n"));
        files.put("assets/images/coin.png", png(8, 8));
        Map<String, byte[]> back = DesignCode.decode(DesignCode.encode(files));
        assertEquals(List.copyOf(files.keySet()), List.copyOf(back.keySet()));
        assertArrayEquals(files.get("menus/shop/page-2.yml"), back.get("menus/shop/page-2.yml"));
    }

    @Test
    void acceptsOnlyKnownPaths() {
        for (String good : List.of("menus/a.yml", "shops/x/y.yml", "badges/vip.yml", "assets/pack.yml",
                "assets/images/a/b.png")) {
            assertTrue(DesignCode.allowedPath(good), good);
        }
        for (String bad : List.of("config.yml", "variables.yml", "stores.yml", "lang/en.yml", "data/x.yml",
                "menus/../config.yml", "/menus/a.yml", "menus\\a.yml", "menus/a.yaml", "menus/A.yml",
                "assets/images/a.gif", "assets/packs/a.zip", "menus//a.yml", "menus/.yml", "C:/menus/a.yml",
                "menus/a.yml\n")) {
            assertFalse(DesignCode.allowedPath(bad), bad);
        }
    }

    @Test
    void refusesWrongSizesVersionsAndContent() throws Exception {
        String good = DesignCode.encode(Map.of("menus/a.yml", bytes("a: 1\n")));
        String[] parts = good.split(":");
        int size = Integer.parseInt(parts[1]);
        refused(parts[0] + ":" + (size - 1) + ":" + parts[2]);
        refused(parts[0] + ":" + (size + 1) + ":" + parts[2]);
        refused("VC2:" + size + ":" + parts[2]);
        refused("VC1:0:" + parts[2]);
        refused("VC1:99999999:" + parts[2]);
        refused("hello");
        refused("VC1:10:!!!!");
        refused(good.substring(0, good.length() - 10));
        refused("x".repeat(DesignCode.MAX_CODE + 1));
        refused(container("../x.yml 2\nab\n"));
        refused(container("menus/a.yml 5000\nab\n"));
        refused(container("menus/a.yml 1\nab\n"));
        refused(container("menus/a.yml 4\na: 1\nmenus/a.yml 4\na: 1\n"));
        refused(container(""));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i <= DesignCode.MAX_FILES; i++) {
            many.append("menus/m").append(i).append(".yml 4\na: 1\n");
        }
        refused(container(many.toString()));
    }

    @Test
    void refusesBombsAndHostileYaml() throws Exception {
        // a small code that would unpack far past the limit is never read further than its declared size
        String huge = DesignCode.pack(new byte[8 * 1024 * 1024]);
        refused(huge);
        refused(huge.replaceFirst(":[0-9]+:", ":100:"));
        for (String yaml : List.of("a: &a [1]\nb: &b [*a, *a, *a, *a, *a, *a, *a, *a]\nc: &c [*b, *b, *b, *b, *b, *b, "
                + "*b, *b]\nd: &d [*c, *c, *c, *c, *c, *c, *c, *c]\ne: [*d, *d, *d, *d, *d, *d, *d, *d]\n",
                "a: " + "[".repeat(30) + "]".repeat(30), "a: !!java.net.URL [\"http://example.invalid\"]",
                "- only a list", "a: [")) {
            refused(container("menus/a.yml " + bytes(yaml).length + "\n" + yaml + "\n"));
        }
        StringBuilder keys = new StringBuilder();
        for (int i = 0; i < 4100; i++) {
            keys.append('k').append(i).append(": 1\n");
        }
        refused(container("menus/a.yml " + keys.length() + "\n" + keys + "\n"));
    }

    @Test
    void redrawsImagesAndRefusesOversizedOnes() throws Exception {
        byte[] image = png(4, 4);
        byte[] padded = java.util.Arrays.copyOf(image, image.length + 100);
        assertTrue(DesignCode.check("assets/images/a.png", padded).length < padded.length);
        assertThrows(DesignCode.Refused.class, () -> DesignCode.check("assets/images/a.png", png(1025, 1)));
        assertThrows(DesignCode.Refused.class, () -> DesignCode.check("assets/images/a.png", bytes("not a png...")));
    }

    /** Damaged codes and containers only ever end in a refusal or an accepted set of allowed files. */
    @Test
    void survivesDamagedInput() throws Exception {
        String base = "VCFILES 1\nmenus/a.yml 26\nschema-version: 1\nrows: 3\n\nassets/pack.yml 4\na: 1\n";
        String code = DesignCode.pack(bytes(base));
        Mutator mutator = new Mutator(20261226);
        for (int round = 0; round < Mutator.rounds(3000); round++) {
            String damaged = round % 2 == 0 ? mutator.text(code) : DesignCode.pack(bytes(mutator.text(base)));
            try {
                DesignCode.decode(damaged).keySet().forEach(path -> assertTrue(DesignCode.allowedPath(path), path));
            } catch (DesignCode.Refused expected) {
                assertTrue(expected.getMessage().length() < 300);
            }
        }
    }

    @Test
    void collectsPartsWithLimitsAndTimeout() throws Exception {
        AtomicLong clock = new AtomicLong();
        ImportBuffer buffer = new ImportBuffer(clock::get);
        assertNull(buffer.add("a", 2, 3, "B"));
        assertNull(buffer.add("a", 1, 3, "A"));
        assertNull(buffer.add("a", 1, 3, "A"));
        assertEquals(2, buffer.received("a"));
        assertEquals("ABC", buffer.add("a", 3, 3, "C"));
        assertEquals(0, buffer.received("a"));
        assertNull(buffer.add("a", 1, 2, "A"));
        clock.set(ImportBuffer.TIMEOUT_MILLIS);
        assertNull(buffer.add("a", 2, 2, "B"), "the first part timed out");
        assertThrows(DesignCode.Refused.class, () -> buffer.add("b", 1, ImportBuffer.MAX_PARTS + 1, "x"));
        assertThrows(DesignCode.Refused.class, () -> buffer.add("b", 0, 2, "x"));
        assertThrows(DesignCode.Refused.class, () -> buffer.add("b", 1, 2, "x".repeat(DesignCode.MAX_CODE + 1)));
        List<String> senders = new ArrayList<>();
        assertThrows(DesignCode.Refused.class, () -> {
            for (int i = 0; i < 40; i++) {
                buffer.add("s" + i, 1, 2, "x");
                senders.add("s" + i);
            }
        });
        assertTrue(senders.size() <= 16);
    }

    @Test
    void readsOnlyPlainInboxFiles(@TempDir Path data) throws Exception {
        WebEditorFiles web = new WebEditorFiles(data);
        web.install(new java.io.ByteArrayInputStream(bytes("<html></html>")));
        Path inbox = data.resolve("web-editor/inbox");
        Files.writeString(inbox.resolve("code.txt"), DesignCode.encode(Map.of("menus/a.yml", bytes("a: 1\n"))) + "\n");
        Files.writeString(inbox.resolve("shop.yml"), "# vibecore-path: shops/farm.yml\na: 1\n");
        Files.writeString(inbox.resolve("bare.yml"), "a: 1\n");
        Files.writeString(inbox.resolve("evil.yml"), "# vibecore-path: ../config.yml\na: 1\n");
        Files.write(inbox.resolve("coin.png"), png(8, 8));
        assertEquals(List.of("menus/a.yml"), List.copyOf(web.read("code.txt").keySet()));
        assertEquals(List.of("shops/farm.yml"), List.copyOf(web.read("shop.yml").keySet()));
        assertEquals(List.of("assets/images/coin.png"), List.copyOf(web.read("coin.png").keySet()));
        for (String name : List.of("bare.yml", "evil.yml", "../config.yml", "missing.txt", "")) {
            assertThrows(DesignCode.Refused.class, () -> web.read(name), name);
        }
        web.done("code.txt");
        assertFalse(web.inbox().contains("code.txt"));
        assertTrue(CoreStateLoader.parseYaml("a: 1", "x", new ArrayList<>()) != null);
    }
}
