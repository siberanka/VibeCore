package com.siberanka.vibecore.editor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.badge.BadgeArt;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.cursor.ScreenParser;
import com.siberanka.vibecore.hud.HudCatalog;
import com.siberanka.vibecore.menu.MenuParser;
import com.siberanka.vibecore.project.Identifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The shipped page and the files its own code wrote ({@code node scripts/web-editor-test.js --fixtures}), read
 * with the plugin's decoder, YAML reader and loaders.
 */
public class WebEditorPageTest {

    public static Map<String, byte[]> fixture(String name) throws IOException, DesignCode.Refused {
        return DesignCode.decode(Files.readString(Path.of("src/test/resources/web-editor", name)));
    }

    public static Map<String, Object> yaml(byte[] content) {
        Map<String, Object> document = CoreStateLoader.parseYaml(new String(content, StandardCharsets.UTF_8), "x",
                new ArrayList<>());
        assertTrue(document != null);
        return document;
    }

    /** The page has one number type, so 3.0 comes back as 3; every loader reads both. */
    private static Object numbers(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new java.util.LinkedHashMap<>();
            map.forEach((key, child) -> copy.put(key, numbers(child)));
            return copy;
        }
        return value instanceof List<?> list ? list.stream().map(WebEditorPageTest::numbers).toList() : value;
    }

    @Test
    void rewrittenBundledDesignsMeanTheSame() throws Exception {
        for (var file : fixture("bundled.vc1").entrySet()) {
            byte[] original = Files.readAllBytes(Path.of("src/main/resources", file.getKey()));
            assertEquals(numbers(yaml(original)), numbers(yaml(file.getValue())), file.getKey());
        }
    }

    @Test
    void designsMadeInTheEditorPassTheLoaders(@TempDir Path data) throws Exception {
        Map<String, byte[]> files = fixture("webmade.vc1");
        var menu = MenuParser.parse(new Identifier("vibecore", "webmade"), yaml(files.get("menus/webmade.yml")),
                material -> true);
        assertTrue(menu.isAccepted(), () -> menu.problems().toString());
        var screen = ScreenParser.parse(new Identifier("vibecore", "webmade"), yaml(files.get("screens/webmade.yml")));
        assertTrue(screen.isAccepted(), () -> screen.problems().toString());
        for (String path : List.of("huds/webmade.yml", "badges/webmade.yml")) {
            Files.createDirectories(data.resolve(path).getParent());
            Files.write(data.resolve(path), files.get(path));
        }
        var huds = HudCatalog.load(data, Map.of(), material -> true);
        assertTrue(huds.isAccepted(), () -> huds.problems().toString());
        var badges = BadgeArt.load(data);
        assertTrue(badges.isAccepted(), () -> badges.problems().toString());
    }

    /** A code copied from the page running in a browser, whose compressor is not the JDK's. */
    @Test
    void aCodeFromTheBrowserDecodes() throws Exception {
        Map<String, byte[]> files = fixture("browser.vc1");
        assertEquals(java.util.Set.of("menus/webshop.yml", "screens/panel.yml", "holograms/sign.yml", "huds/main.yml",
                "badges/vip.yml", "assets/images/coin.png"), files.keySet());
        assertTrue(MenuParser.parse(new Identifier("vibecore", "webshop"), yaml(files.get("menus/webshop.yml")),
                material -> true).isAccepted());
        assertTrue(ScreenParser.parse(new Identifier("vibecore", "panel"), yaml(files.get("screens/panel.yml")))
                .isAccepted());
    }

    @Test
    void pageIsSelfContainedUnderAStrictPolicy() throws IOException, NoSuchAlgorithmException {
        String page = Files.readString(Path.of("docs/web-editor/index.html")).replace("\r\n", "\n");
        assertFalse(Pattern.compile("innerHTML|outerHTML|insertAdjacentHTML|document\\.write|\\beval\\(|new Function|"
                + "fetch\\(|XMLHttpRequest|WebSocket|sendBeacon|(src|href)=[\"']https?:").matcher(page).find());
        assertTrue(page.contains("default-src 'none'") && page.contains("connect-src 'none'"));
        for (String tag : List.of("script", "style")) {
            String body = page.substring(page.indexOf("<" + tag + ">") + tag.length() + 2,
                    page.indexOf("</" + tag + ">"));
            String hash = Base64.getEncoder().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8)));
            assertTrue(page.contains(tag + "-src 'sha256-" + hash + "'"),
                    "run node scripts/web-editor-csp.js after changing the " + tag);
        }
        try (var bundled = getClass().getResourceAsStream("/web-editor/index.html")) {
            assertArrayEquals(Files.readAllBytes(Path.of("docs/web-editor/index.html")), bundled.readAllBytes());
        }
    }
}
