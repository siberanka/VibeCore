package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class BedrockPackTest {

    private static final UUID SERVER = new UUID(1, 2);

    private static AssetImage image(int width, int height, int color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, color);
            }
        }
        return AssetImage.of("test", image).orThrow();
    }

    private static PackSource source(int color) {
        Map<String, PackSource.Glyph> glyphs = new LinkedHashMap<>();
        glyphs.put("coin", new PackSource.Glyph("coin", image(8, 8, color), 8, 7));
        glyphs.put("wide", new PackSource.Glyph("wide", image(32, 8, color), 8, 7));
        glyphs.put("far", new PackSource.Glyph("far", image(9, 9, color), 9, 7));
        Map<String, PackSource.Item> items = new LinkedHashMap<>();
        items.put("ruby", new PackSource.Item("ruby", image(16, 32, color)));
        items.put("vc_hub_chest", new PackSource.Item("vc_hub_chest", image(16, 16, color)));
        return new PackSource(glyphs, items);
    }

    private static final Map<String, Integer> CODES = Map.of("coin", 0xE200, "wide", 0xE213, "far", 0xF8FF);

    private static BedrockPackCompiler.Output build(int color, UUID server) {
        return BedrockPackCompiler.compile(source(color), CODES, Map.of("ruby", Set.of("paper", "emerald")),
                List.of(new PackImports.Imported("other.zip", "", "x",
                        Map.of("assets/other/lang/tr_tr.json", "{\"a.b\": \"C\\nD\"}".getBytes(StandardCharsets.UTF_8)))),
                server);
    }

    private static Map<String, byte[]> unzip(byte[] pack) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(pack))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        }
        return files;
    }

    private static JsonObject json(byte[] bytes) {
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void theSameInputGivesTheSameBytesAndOtherInputAnotherVersion() {
        var first = build(0xFFFF0000, SERVER);
        var again = build(0xFFFF0000, SERVER);
        assertArrayEquals(first.pack(), again.pack());
        assertArrayEquals(first.mappings(), again.mappings());
        assertEquals(first.version(), again.version());

        var changed = build(0xFF00FF00, SERVER);
        assertEquals(first.uuid(), changed.uuid());
        assertNotEquals(first.version(), changed.version());
        assertNotEquals(first.uuid(), build(0xFFFF0000, new UUID(3, 4)).uuid());
    }

    @Test
    void theManifestDescribesAResourcePackWithDistinctStableIds() throws IOException {
        var output = build(0xFFFF0000, SERVER);
        JsonObject manifest = json(unzip(output.pack()).get("manifest.json"));
        assertEquals(2, manifest.get("format_version").getAsInt());
        JsonObject header = manifest.getAsJsonObject("header");
        JsonObject module = manifest.getAsJsonArray("modules").get(0).getAsJsonObject();
        assertEquals("resources", module.get("type").getAsString());
        assertEquals(output.uuid().toString(), header.get("uuid").getAsString());
        assertNotEquals(header.get("uuid"), module.get("uuid"));
        JsonArray version = header.getAsJsonArray("version");
        assertEquals(output.version(),
                version.get(0).getAsInt() + "." + version.get(1).getAsInt() + "." + version.get(2).getAsInt());
        assertEquals(3, header.getAsJsonArray("min_engine_version").size());
    }

    @Test
    void charactersSitInTheCellOfTheirCodePoint() throws IOException {
        var output = build(0xFFFF0000, SERVER);
        var files = unzip(output.pack());
        assertEquals(3, output.glyphs());
        BufferedImage page = ImageIO.read(new ByteArrayInputStream(files.get("font/glyph_E2.png")));
        // the widest picture of the page is 32 pixels, so cells are 32 pixels
        assertEquals(512, page.getWidth());
        assertEquals(512, page.getHeight());
        // coin, cell 0: an 8x8 picture grows by four and fills the cell
        assertEquals(0xFFFF0000, page.getRGB(0, 0));
        assertEquals(0xFFFF0000, page.getRGB(31, 31));
        // wide, U+E213: row 1, column 3; 32x8 stays as wide and is centred vertically
        assertEquals(0, page.getRGB(3 * 32, 32));
        assertEquals(0xFFFF0000, page.getRGB(3 * 32, 32 + 12));
        assertEquals(0xFFFF0000, page.getRGB(3 * 32 + 31, 32 + 19));
        assertEquals(0, page.getRGB(3 * 32, 32 + 20));
        BufferedImage last = ImageIO.read(new ByteArrayInputStream(files.get("font/glyph_F8.png")));
        assertEquals(256, last.getWidth());
        assertEquals(0xFFFF0000, last.getRGB(15 * 16, 15 * 16 + 4));
        assertNull(files.get("font/glyph_E3.png"));
        assertEquals(16, BedrockPackCompiler.cell(1));
        assertEquals(64, BedrockPackCompiler.cell(256));
    }

    @Test
    void itemTexturesAreMappedForEveryBaseMaterialAndTheHubStaysOut() throws IOException {
        var output = build(0xFFFF0000, SERVER);
        var files = unzip(output.pack());
        assertEquals(1, output.items());
        BufferedImage texture = ImageIO.read(new ByteArrayInputStream(files.get("textures/items/vibecore/ruby.png")));
        assertEquals(16, texture.getHeight());
        assertFalse(files.containsKey("textures/items/vibecore/vc_hub_chest.png"));
        assertNotNull(json(files.get("textures/item_texture.json")).getAsJsonObject("texture_data")
                .getAsJsonObject("vibecore.ruby"));
        JsonObject mappings = json(output.mappings());
        assertEquals(2, mappings.get("format_version").getAsInt());
        JsonObject items = mappings.getAsJsonObject("items");
        assertEquals(Set.of("minecraft:emerald", "minecraft:paper"), items.keySet());
        JsonObject definition = items.getAsJsonArray("minecraft:paper").get(0).getAsJsonObject();
        // Geyser fails to read these on a Turkish JVM (its enum parsing follows the default locale)
        assertFalse(definition.has("type"));
        assertFalse(definition.getAsJsonObject("bedrock_options").has("creative_category"));
        assertEquals("vibecore:ruby", definition.get("model").getAsString());
        assertEquals("vibecore:ruby.paper", definition.get("bedrock_identifier").getAsString());
        assertEquals("vibecore.ruby", definition.getAsJsonObject("bedrock_options").get("icon").getAsString());
        String turkish = new String(files.get("texts/tr_TR.lang"), StandardCharsets.UTF_8);
        assertTrue(turkish.contains("a.b=C D\n"));
        assertTrue(turkish.contains("item.vibecore:ruby.paper.name=Ruby\n"));
    }
}
