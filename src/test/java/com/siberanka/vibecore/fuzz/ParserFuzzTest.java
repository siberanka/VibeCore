package com.siberanka.vibecore.fuzz;

import com.siberanka.vibecore.badge.BadgeCatalog;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.cursor.ScreenParser;
import com.siberanka.vibecore.hud.HudCatalog;
import com.siberanka.vibecore.menu.CommandTemplate;
import com.siberanka.vibecore.menu.MenuArguments;
import com.siberanka.vibecore.menu.MenuParser;
import com.siberanka.vibecore.menu.MenuPlaceholders;
import com.siberanka.vibecore.pack.AssetImage;
import com.siberanka.vibecore.pack.HostAddress;
import com.siberanka.vibecore.pack.PackImports;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.pack.registry.StableIdRegistry;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.runtime.ChatInput;
import com.siberanka.vibecore.shop.ShopLedger;
import com.siberanka.vibecore.shop.ShopParser;
import com.siberanka.vibecore.variable.VariableStore;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * Feeds every parser of untrusted input damaged data. A parser may refuse its
 * input, but it must not throw, hang or run out of stack.
 */
@Timeout(value = 5, unit = TimeUnit.MINUTES)
class ParserFuzzTest {

    private static final Identifier ID = new Identifier("vibecore", "fuzz");

    @TempDir
    Path folder;

    private static String resource(String name) {
        try (InputStream in = ParserFuzzTest.class.getResourceAsStream("/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException impossible) {
            throw new UncheckedIOException(impossible);
        }
    }

    private void repeat(int normal, BiConsumer<Mutator, Integer> body) {
        Mutator mutator = new Mutator(20261223L);
        for (int round = 0; round < Mutator.rounds(normal); round++) {
            try {
                body.accept(mutator, round);
            } catch (Throwable failure) {
                throw new AssertionError("round " + round + " of the fixed seed failed", failure);
            }
        }
    }

    private Map<String, Object> document(String yaml) {
        try {
            Path file = folder.resolve("document.yml");
            Files.write(file, yaml.getBytes(StandardCharsets.UTF_8));
            return CoreStateLoader.readYaml(file, "document.yml", new ArrayList<>());
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    @Test
    void damagedYamlText() {
        List<String> seeds = List.of(resource("menus/example.yml"), resource("shops/example.yml"),
                "a: &a {b: [1, 2]}\nc: *a\n<<: *a\n");
        repeat(1500, (mutator, round) -> document(mutator.text(seeds.get(round % seeds.size()))));
    }

    @SuppressWarnings("unchecked")
    private void documents(String name, BiConsumer<Map<String, Object>, Mutator> parser) {
        Map<String, Object> seed = document(resource(name));
        repeat(1500, (mutator, round) -> {
            if (mutator.tree(seed) instanceof Map<?, ?> damaged) {
                parser.accept((Map<String, Object>) damaged, mutator);
            }
        });
    }

    @Test
    void damagedMenus() {
        documents("menus/example.yml", (damaged, mutator) -> MenuParser.parse(ID, damaged, key -> true));
        documents("menus/paged.yml", (damaged, mutator) -> MenuParser.parse(ID, damaged, key -> true));
    }

    @Test
    void damagedShops() {
        documents("shops/example.yml", (damaged, mutator) -> ShopParser.parse(ID, damaged, key -> true, key -> 64));
    }

    @Test
    void damagedScreens() {
        documents("screens/example.yml", (damaged, mutator) -> ScreenParser.parse(ID, damaged));
        documents("screens/admin.yml", (damaged, mutator) -> ScreenParser.parse(ID, damaged));
    }

    private void folderOf(String directory, String resource, Runnable load) {
        String seed = resource(resource);
        repeat(400, (mutator, round) -> {
            try {
                Path target = folder.resolve(directory);
                Files.createDirectories(target);
                // getBytes replaces lone surrogates, so the file is written whatever the damage was
                Files.write(target.resolve("fuzz.yml"), mutator.text(seed).getBytes(StandardCharsets.UTF_8));
                load.run();
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
    }

    @Test
    void damagedHudsAndBadges() {
        folderOf("huds", "huds/example.yml", () -> HudCatalog.load(folder, Map.of(), key -> true));
        folderOf("badges", "badges/vip.yml", () -> {
            BadgeCatalog.load(folder, java.util.Set.of());
            PackSource.load(folder);
        });
    }

    @Test
    void damagedImages() {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try {
            ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", png);
        } catch (IOException impossible) {
            throw new UncheckedIOException(impossible);
        }
        repeat(3000, (mutator, round) -> AssetImage.read("fuzz", mutator.bytes(png.toByteArray()), 256, 256));
    }

    @Test
    void damagedArchives() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (String name : List.of("pack.mcmeta", "assets/minecraft/font/default.json", "other/file")) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write("{\"providers\":[{\"type\":\"space\",\"advances\":{\"a\":1}}]}"
                        .getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        Path packs = folder.resolve("assets").resolve("packs");
        Files.createDirectories(packs);
        repeat(600, (mutator, round) -> {
            try {
                Files.write(packs.resolve("a.zip"), mutator.bytes(buffer.toByteArray()));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
            PackImports.read(folder, List.of(new PackSource.Merge("a.zip", "")));
        });
    }

    @Test
    void damagedStoredFiles() {
        String player = UUID.randomUUID().toString();
        String variables = "vibecore-variables 1\nplayer " + player + " vibecore:a text aGVsbG8\n"
                + "global - vibecore:b number 1.5\n";
        String registry = StableIdRegistry.glyphs("glyph:vibecore", 0xE200, 0xF8FF).serialize();
        String trade = "2026-12-05T10:15:30Z shop-trade player=" + player
                + " name=Steve shop=farm entry=wheat kind=buy material=wheat amount=16 price=24";
        repeat(3000, (mutator, round) -> {
            VariableStore.create(List.of(), 16).orThrow().loadPersistent(mutator.text(variables));
            StableIdRegistry.deserialize(mutator.text(registry));
            ShopLedger.parse(mutator.text(trade));
        });
    }

    @Test
    void damagedTextInputs() {
        repeat(20_000, (mutator, round) -> {
            String text = mutator.noise();
            ChatInput.validate(text, 256, null);
            Identifier.parse("id", text);
            MenuArguments.sanitize(List.of(text));
            MenuPlaceholders.expand(text, MenuPlaceholders.Context.NONE);
            MenuPlaceholders.expand(mutator.text("{lang:shop.a|b}{price:1.5/x}{quota:left:a/b/buy}{item:stone}"),
                    MenuPlaceholders.Context.NONE);
            CommandTemplate.parse("run", mutator.text("give <player> <var:a> {x}"));
            HostAddress.publicBase(mutator.text("http://play.example.com:8163/"));
            HostAddress.validBind(text);
        });
    }
}
