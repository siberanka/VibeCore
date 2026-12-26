package com.siberanka.vibecore.hologram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.pack.AnimatedImage;
import com.siberanka.vibecore.pack.PackCompiler;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.pack.QrCode;
import com.siberanka.vibecore.pack.SkinFace;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import com.siberanka.vibecore.project.Identifier;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MediaTest {

    private static final int[] COLOURS = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF};

    @TempDir
    Path data;

    static byte[] gif(int width, int height, int frames, int delayCentis) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        var out = new ByteArrayOutputStream();
        try (var stream = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(stream);
            writer.prepareWriteSequence(null);
            for (int frame = 0; frame < frames; frame++) {
                BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        image.setRGB(x, y, COLOURS[frame % COLOURS.length]);
                    }
                }
                IIOMetadata metadata = writer.getDefaultImageMetadata(
                        ImageTypeSpecifier.createFromRenderedImage(image), null);
                String format = metadata.getNativeMetadataFormatName();
                IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(format);
                IIOMetadataNode control = new IIOMetadataNode("GraphicControlExtension");
                control.setAttribute("disposalMethod", "none");
                control.setAttribute("userInputFlag", "FALSE");
                control.setAttribute("transparentColorFlag", "FALSE");
                control.setAttribute("delayTime", Integer.toString(delayCentis));
                control.setAttribute("transparentColorIndex", "0");
                root.appendChild(control);
                metadata.setFromTree(format, root);
                writer.writeToSequence(new IIOImage(image, null, metadata), null);
            }
            writer.endWriteSequence();
        }
        return out.toByteArray();
    }

    private static byte[] png(BufferedImage image) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    /** A PNG header that claims a huge picture, with no pixel data behind it. */
    private static byte[] claimedPng(int width, int height) {
        ByteBuffer ihdr = ByteBuffer.allocate(17);
        ihdr.put(new byte[] {'I', 'H', 'D', 'R'}).putInt(width).putInt(height)
                .put(new byte[] {8, 6, 0, 0, 0});
        CRC32 crc = new CRC32();
        crc.update(ihdr.array());
        return ByteBuffer.allocate(8 + 4 + 17 + 4)
                .put(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}).putInt(13).put(ihdr.array())
                .putInt((int) crc.getValue()).array();
    }

    @Test
    void gifFramesAndTimingAreDecoded() throws IOException {
        AnimatedImage image = AnimatedImage.read("a", gif(8, 4, 3, 25)).orThrow();
        assertEquals(3, image.frames().size());
        assertEquals(List.of(250, 250, 250), image.millis());
        assertEquals(COLOURS[1], image.frames().get(1).getRGB(3, 2));
        // a delay too short to mean anything plays at ten frames a second
        assertEquals(List.of(100), AnimatedImage.read("b", gif(2, 2, 1, 1)).orThrow().millis());
        assertEquals(4, image.scaled(4).width());
        assertEquals(2, image.scaled(4).height());
    }

    @Test
    void refusesBombsForeignFormatsAndDamage() throws IOException {
        assertFalse(AnimatedImage.read("a", claimedPng(60_000, 60_000)).isAccepted());
        byte[] huge = gif(4, 4, 1, 10);
        huge[6] = (byte) 0xFF;
        huge[7] = (byte) 0xFF;
        assertEquals("dimensions", AnimatedImage.read("b", huge).problems().getFirst().code());
        assertEquals("frames", AnimatedImage.read("c", gif(2, 2, AnimatedImage.MAX_FRAMES + 1, 10))
                .problems().getFirst().code());
        assertEquals("format", AnimatedImage.read("d", new byte[] {'B', 'M', 1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
                11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26}).problems().getFirst().code());
        assertFalse(AnimatedImage.read("e", java.util.Arrays.copyOf(gif(8, 8, 2, 10), 40)).isAccepted());
        assertFalse(AnimatedImage.read("f", new byte[AnimatedImage.MAX_BYTES + 1]).isAccepted());
        assertFalse(AnimatedImage.load(data, "../escape.png", "g").isAccepted());
    }

    private void hologram(String yaml) throws IOException {
        Files.createDirectories(data.resolve("holograms"));
        Files.writeString(data.resolve("holograms/h.yml"), yaml);
    }

    private void image(String name, byte[] bytes) throws IOException {
        Files.createDirectories(data.resolve("assets/images"));
        Files.write(data.resolve("assets/images/" + name), bytes);
    }

    private HologramDesign design() {
        return HologramCatalog.load(data, Map.of(), "diamond"::equals, block -> true).orThrow()
                .design(new Identifier("vibecore", "h")).orElseThrow();
    }

    @Test
    void canvasElementsParseWithPlacement() throws IOException {
        image("banner.gif", gif(32, 16, 3, 20));
        hologram("""
                schema-version: 1
                billboard: fixed
                slides:
                  - elements:
                      - image: {file: banner.gif, width: 32}
                        offset: [1, 2, 0]
                        anchor: top-left
                        rotation: [0, 0, 90]
                        layer: 2
                      - text: "Hello"
                        billboard: center
                      - head: {skin: viewer}
                      - face: {skin: "file:steve.png", hat: false}
                      - qr: {text: "https://example.org"}
                """);
        var elements = design().slideAt(0).elements();
        assertEquals(5, elements.size());
        var picture = (HologramDesign.Picture) elements.get(0).content();
        assertEquals(3, picture.glyphs().size());
        assertEquals(32, picture.width());
        assertEquals(16, picture.height());
        assertEquals(1, picture.frameAt(250));
        assertEquals(HologramDesign.Anchor.TOP_LEFT, elements.get(0).anchor());
        assertEquals(HologramDesign.Billboard.FIXED, elements.get(0).billboard());
        assertEquals(HologramDesign.Billboard.CENTER, elements.get(1).billboard());
        assertEquals(new HologramDesign.Face("file:steve.png", false, 0.5f), elements.get(3).content());
        var qr = (HologramDesign.Picture) elements.get(4).content();
        // version 2 is 25 modules, plus the quiet zone, at two font pixels each
        assertEquals(66, qr.width());
    }

    @Test
    void canvasAndMediaErrorsAreNamed() throws IOException {
        hologram("""
                schema-version: 1
                slides:
                  - lines: [a]
                    elements: [{text: b}]
                  - elements:
                      - text: hi
                        anchor: left
                        offset: [1, 2]
                      - face: {skin: "file:../x.png"}
                      - head: {skin: "http://example.org/skin.png"}
                      - image: {file: missing.png}
                      - qr: {text: ""}
                """);
        var paths = HologramCatalog.load(data, Map.of(), key -> true, block -> true).problems().stream()
                .map(Problem::path).toList();
        for (String path : List.of("slides[0]", "slides[1].elements[0].anchor", "slides[1].elements[0].offset",
                "slides[1].elements[1].face.skin", "slides[1].elements[2].head.skin",
                "slides[1].elements[3].image.file", "slides[1].elements[4].qr.text")) {
            assertTrue(paths.contains("holograms/h.yml: " + path), path + " in " + paths);
        }
    }

    @Test
    void picturesBecomePackGlyphsSharedBetweenDesigns() throws IOException {
        image("a.gif", gif(16, 16, 3, 10));
        hologram("""
                schema-version: 1
                slides:
                  - lines: [{image: {file: a.gif}}, {image: {file: a.gif}}, {qr: {text: hi}}, {face: {}}]
                """);
        PackSource source = PackSource.load(data).orThrow();
        assertEquals(5, source.glyphs().size(), source.glyphs().keySet().toString());
        var picture = (HologramDesign.Picture) design().slideAt(0).lines().getFirst();
        assertTrue(source.glyphs().keySet().containsAll(picture.glyphs()));
        assertEquals(13, source.glyphs().get(picture.glyphs().getFirst()).ascent());
        assertTrue(source.glyphs().containsKey(PackSource.PIXEL));
        // the client drops the whole font when one character's ascent is above its height
        source.glyphs().values().forEach(glyph -> assertTrue(glyph.ascent() <= glyph.height(), glyph.id()));
        var pack = PackCompiler.compile(source, StableIdRegistry.glyphs("glyph:vibecore", 0xE200, 0xF8FF))
                .orThrow();
        assertFalse(pack.spaces().isEmpty(), "cell art needs the negative space");
    }

    @Test
    void generatedPixelCharactersAreLoadable() throws IOException {
        Files.createDirectories(data.resolve("badges"));
        Files.writeString(data.resolve("badges/a.yml"), "schema-version: 1\nstyle: {text: A}\n");
        Files.writeString(data.resolve("config.yml"), "modules:\n  editor: true\n");
        var glyphs = PackSource.load(data).orThrow().glyphs();
        assertEquals(4, glyphs.size());
        glyphs.values().forEach(glyph -> assertTrue(glyph.ascent() <= glyph.height(), glyph.id()));
    }

    @Test
    void packGlyphsCanBeQrCodes() throws IOException {
        Files.createDirectories(data.resolve("assets"));
        Files.writeString(data.resolve("assets/pack.yml"), """
                schema-version: 1
                glyphs:
                  invite: {qr: "https://example.org/invite"}
                """);
        var glyph = PackSource.load(data).orThrow().glyphs().get("invite");
        assertEquals(64, glyph.height());
        assertEquals(glyph.image().width(), glyph.image().height());
    }

    @Test
    void anchorsStayOnTheirOffsetUnderRotation() {
        var element = new HologramDesign.Element(new HologramDesign.Text("x"), 1, 2, 0,
                HologramDesign.Anchor.TOP, 0, 0, 180, 1, HologramDesign.Billboard.FIXED, 0);
        var at = HologramModule.place(element, 1, 2, 1, true);
        // the top middle of a bottom-anchored display is one block up; turned upside down it is one block down
        Vector3f anchor = at.rotation().transform(new Vector3f(0, 1, 0)).add(at.offset());
        assertEquals(1, anchor.x, 1e-5);
        assertEquals(2, anchor.y, 1e-5);
        var scaled = HologramModule.place(element, 2, 4, 2, true);
        assertEquals(2, new Vector3f(scaled.rotation().transform(new Vector3f(0, 2, 0))).add(scaled.offset()).x,
                1e-5);
    }

    @Test
    void facesReadTheHeadAndHatOfASkin() {
        BufferedImage skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        skin.setRGB(8, 8, 0xFF112233);
        skin.setRGB(9, 8, 0xFF445566);
        skin.setRGB(41, 8, 0xFFAABBCC);
        assertEquals(0xFF112233, SkinFace.cells(skin, true)[0]);
        assertEquals(0xFFAABBCC, SkinFace.cells(skin, true)[1]);
        assertEquals(0xFF445566, SkinFace.cells(skin, false)[1]);
        assertNull(SkinFace.cells(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), true));
    }

    @Test
    void skinsComeOnlyFromTheTextureServer() {
        String hash = "0123456789abcdef0123456789abcdef";
        assertEquals("https://textures.minecraft.net/texture/" + hash,
                SkinSource.official("http://textures.minecraft.net/texture/" + hash));
        for (String url : List.of("http://example.org/texture/" + hash,
                "http://textures.minecraft.net.example.org/texture/" + hash,
                "http://user@textures.minecraft.net/texture/" + hash,
                "http://textures.minecraft.net:8080/texture/" + hash,
                "file:///texture/" + hash, "http://textures.minecraft.net/texture/../" + hash,
                "http://textures.minecraft.net/texture/" + hash + "?x=1")) {
            assertNull(SkinSource.official(url), url);
        }
    }

    @Test
    void qrCodesHaveFindersAndGrowWithTheText() throws IOException {
        assertEquals(29, QrCode.image("HELLO").getWidth());
        assertEquals(57 + 8, QrCode.image("x".repeat(QrCode.MAX_BYTES)).getWidth());
        assertFalse(QrCode.fits("x".repeat(QrCode.MAX_BYTES + 1)));
        // written out so an outside reader can check them
        Path out = Path.of("target", "qr");
        Files.createDirectories(out);
        int number = 0;
        for (String text : List.of("HELLO", "https://example.org/invite?code=abc123", "Türkçe İÇERİK ğüşı",
                "v".repeat(100), "w".repeat(150), "x".repeat(QrCode.MAX_BYTES))) {
            BufferedImage image = QrCode.image(text);
            assertNotNull(image);
            Files.write(out.resolve(number + ".png"), png(image));
            Files.writeString(out.resolve(number++ + ".txt"), text);
        }
    }
}
