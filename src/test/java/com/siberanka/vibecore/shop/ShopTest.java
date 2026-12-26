package com.siberanka.vibecore.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.menu.ClickChannel;
import com.siberanka.vibecore.menu.MenuCatalog;
import com.siberanka.vibecore.menu.MenuDefinition;
import com.siberanka.vibecore.menu.MenuItem;
import com.siberanka.vibecore.menu.MenuParser;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

class ShopTest {

    private static final Identifier FARM = new Identifier("vibecore", "farm");
    private static final Set<String> UNKNOWN = Set.of("nonsense_item");

    private static boolean exists(String key) {
        return !UNKNOWN.contains(key);
    }

    private static int stack(String key) {
        return key.equals("ender_pearl") || key.equals("honey_bottle") ? 16 : key.equals("diamond_sword") ? 1 : 64;
    }

    private static Map<String, Object> entry(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((String) pairs[index], pairs[index + 1]);
        }
        return map;
    }

    private static Map<String, Object> shop(Map<String, Object> entries) {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", "<green>Farm {page}/{pages}");
        document.put("open-command", List.of("farmshop"));
        document.put("entries", entries);
        return document;
    }

    private static Result<ShopDefinition> parse(Map<String, Object> document) {
        return ShopParser.parse(FARM, document, ShopTest::exists, ShopTest::stack);
    }

    private static ShopDefinition farm() {
        Map<String, Object> entries = new LinkedHashMap<>();
        entries.put("wheat", entry("material", "wheat", "amount", 16, "buy", 24.0, "sell", 8.0));
        entries.put("diamond", entry("material", "diamond", "amount", 1, "buy", 500));
        entries.put("carrot", entry("material", "carrot", "amount", 16, "sell", 10, "lore", List.of("<gray>Fresh")));
        return parse(shop(entries)).orThrow();
    }

    private static Result<MenuDefinition> asMenu(Map<String, Object> document, Identifier id) {
        return MenuParser.parse(id, document, ShopTest::exists);
    }

    // ---- parsing

    @Test
    void parsesAShopWithDefaults() {
        ShopDefinition shop = farm();
        assertEquals(6, shop.rows());
        assertFalse(shop.confirm());
        assertEquals(4, shop.shiftMultiplier());
        assertEquals(List.of("farmshop"), shop.openCommands());
        assertEquals(3, shop.entries().size());
        assertEquals(new java.math.BigDecimal("24"), shop.entries().getFirst().buy());
        assertNull(shop.entries().get(1).sell(), "sell omitted means it cannot be sold");
        assertEquals(List.of("wheat", "diamond", "carrot"), shop.entries().stream().map(ShopDefinition.Entry::key).toList(),
                "file order is kept");
    }

    private static List<String> problemPaths(Map<String, Object> entries) {
        return parse(shop(entries)).problems().stream().map(Problem::path).toList();
    }

    @Test
    void badPricesAreAllReported() {
        Map<String, Object> entries = new LinkedHashMap<>();
        entries.put("nan", entry("material", "wheat", "buy", Double.NaN));
        entries.put("inf", entry("material", "wheat", "buy", Double.POSITIVE_INFINITY));
        entries.put("negative", entry("material", "wheat", "sell", -1));
        entries.put("zero", entry("material", "wheat", "buy", 0));
        entries.put("huge", entry("material", "wheat", "buy", 100000001));
        entries.put("decimals", entry("material", "wheat", "buy", 1.234));
        entries.put("text", entry("material", "wheat", "buy", "cheap"));
        entries.put("none", entry("material", "wheat"));
        List<String> paths = problemPaths(entries);
        for (String expected : List.of("entries.nan.buy", "entries.inf.buy", "entries.negative.sell", "entries.zero.buy",
                "entries.huge.buy", "entries.decimals.buy", "entries.text.buy", "entries.none.buy")) {
            assertTrue(paths.contains(expected), expected + " in " + paths);
        }
    }

    @Test
    void amountsMaterialsAndKeysAreChecked() {
        Map<String, Object> entries = new LinkedHashMap<>();
        entries.put("zero", entry("material", "wheat", "amount", 0, "buy", 1));
        entries.put("big", entry("material", "wheat", "amount", 65, "buy", 1));
        entries.put("pearls", entry("material", "ender_pearl", "amount", 17, "buy", 1));
        entries.put("sword", entry("material", "diamond_sword", "amount", 2, "buy", 1));
        entries.put("ghost", entry("material", "nonsense_item", "buy", 1));
        entries.put("Bad Key", entry("material", "wheat", "buy", 1));
        entries.put("typo", entry("material", "wheat", "buy", 1, "price", 3));
        entries.put("float", entry("material", "wheat", "amount", 1.5, "buy", 1));
        List<String> paths = problemPaths(entries);
        for (String expected : List.of("entries.zero.amount", "entries.big.amount", "entries.pearls.amount",
                "entries.sword.amount", "entries.ghost.material", "entries.Bad Key", "entries.typo.price",
                "entries.float.amount")) {
            assertTrue(paths.contains(expected), expected + " in " + paths);
        }
        assertTrue(parse(shop(Map.of("ok", entry("material", "ender_pearl", "amount", 16, "buy", 1)))).isAccepted());
    }

    @Test
    void shopLevelProblemsAreReported() {
        Map<String, Object> document = shop(Map.of("a", entry("material", "wheat", "buy", 1)));
        document.put("open-command", List.of("farmshop", "farmshop", "/bad"));
        document.put("rows", 9);
        document.put("permission", "Bad Node");
        document.put("shift-multiplier", 0);
        document.put("filler", "nonsense_item");
        document.put("category", entry("icon", "nonsense_item"));
        document.put("feedback", entry("buy-sound", "Not A Sound"));
        document.put("unknown", 1);
        List<String> paths = parse(document).problems().stream().map(Problem::path).toList();
        for (String expected : List.of("open-command", "rows", "permission", "shift-multiplier", "filler",
                "category.name", "category.icon", "feedback.buy-sound", "unknown")) {
            assertTrue(paths.contains(expected), expected + " in " + paths);
        }
        assertEquals(2, paths.stream().filter("open-command"::equals).count(), "duplicate and bad format");
        assertFalse(parse(shop(Map.of())).isAccepted(), "a shop needs entries");
    }

    @Test
    void hubFileIsValidated() {
        assertTrue(ShopParser.parseHub(entry("schema-version", 1, "open-command", "vcshops")).isAccepted());
        assertFalse(ShopParser.parseHub(entry("schema-version", 1, "open-command", "bad name")).isAccepted());
        assertFalse(ShopParser.parseHub(entry("schema-version", 1, "extra", 1)).isAccepted());
    }

    // ---- generated menu

    @Test
    void generatedMenuHasLayoutLoreStatesAndActions() {
        ShopDefinition shop = farm();
        Map<Identifier, Map<String, Object>> documents = ShopMenus.compile(shop, ShopMenus.Naming.live(null));
        assertEquals(List.of(new Identifier("vibecore", "shops/farm")), List.copyOf(documents.keySet()));
        MenuDefinition menu = asMenu(documents.values().iterator().next(), documents.keySet().iterator().next()).orThrow();

        assertEquals(List.of("farmshop"), menu.openCommands());
        assertEquals(5, menu.pages().slots().size() / 7 + 1, "four region rows on six rows");
        assertEquals(28, menu.pages().perPage());
        assertEquals(1, menu.pageCount());
        assertEquals(List.of(48, 49, 50, 53), List.of(
                slotOf(menu, "previous"), slotOf(menu, "counter"), slotOf(menu, "next"), slotOf(menu, "close")));
        assertNull(menu.items().stream().filter(item -> item.key().equals("hub")).findFirst().orElse(null));
        MenuItem filler = menu.items().stream().filter(item -> item.key().equals("filler")).findFirst().orElseThrow();
        assertFalse(filler.slots().contains(10) || filler.slots().contains(49), "filler skips the region and buttons");
        assertEquals(54 - 28 - 4, filler.slots().size());
        assertEquals(1, menu.items().stream().filter(item -> item.key().equals("previous")).findFirst().orElseThrow()
                .states().size(), "previous greys out without a previous page");

        MenuItem wheat = menu.pages().entries().get(0);
        assertEquals(16, wheat.base().amount());
        assertEquals("{lang:shop.lore.buy|16|24}", wheat.base().lore().get(0));
        assertEquals("{lang:shop.lore.sell|16|8}", wheat.base().lore().get(1));
        assertEquals(3, wheat.states().size(), "cannot afford, cannot afford and has none, has none");
        assertEquals("{lang:shop.lore.buy-short|16|24}", wheat.states().get(1).look().lore().get(0));
        assertEquals(List.of("money-take", "item-give", "shop-trade", "sound", "message"), types(wheat, ClickChannel.LEFT));
        assertEquals(List.of("item-take", "money-give", "shop-trade", "sound", "message"), types(wheat, ClickChannel.RIGHT));
        assertEquals(List.of("money-take", "item-give", "shop-trade", "sound", "message"), types(wheat, ClickChannel.SHIFT_LEFT));
        assertEquals(List.of("sell-all", "shop-trade", "sound", "message"), types(wheat, ClickChannel.SHIFT_RIGHT));
        assertEquals("64", emit(wheat, ClickChannel.SHIFT_LEFT, 1).arguments().get("amount"), "four bundles of 16");
        assertEquals("96", emit(wheat, ClickChannel.SHIFT_LEFT, 0).arguments().get("amount"), "4 x 24 money");
        assertEquals("2304", emit(wheat, ClickChannel.SHIFT_RIGHT, 0).arguments().get("max"));

        MenuItem diamond = menu.pages().entries().get(1);
        assertTrue(diamond.actionsFor(ClickChannel.RIGHT).isEmpty(), "no sell price, no sell click");
        assertEquals(1, diamond.states().size());
        MenuItem carrot = menu.pages().entries().get(2);
        assertTrue(carrot.actionsFor(ClickChannel.LEFT).isEmpty());
        assertEquals("<gray>Fresh", carrot.base().lore().get(0), "extra lore comes first");
    }

    private static int slotOf(MenuDefinition menu, String key) {
        return menu.items().stream().filter(item -> item.key().equals(key)).findFirst().orElseThrow().slots().getFirst();
    }

    private static List<String> types(MenuItem item, ClickChannel channel) {
        return item.actionsFor(channel).stream().map(action -> ((com.siberanka.vibecore.logic.Action.Emit) action).type()).toList();
    }

    private static com.siberanka.vibecore.logic.Action.Emit emit(MenuItem item, ClickChannel channel, int index) {
        return (com.siberanka.vibecore.logic.Action.Emit) item.actionsFor(channel).get(index);
    }

    @Test
    void feedbackOverridesAndConfirmGenerateSelectors() {
        Map<String, Object> document = shop(new LinkedHashMap<>(Map.of("diamond",
                entry("material", "diamond", "buy", 500, "sell", 100, "confirm", true))));
        document.put("feedback", entry("buy-message", "Got {amount}x {item} for {price}", "buy-sound", "none"));
        ShopDefinition shop = parse(document).orThrow();
        Map<Identifier, Map<String, Object>> documents = ShopMenus.compile(shop, ShopMenus.Naming.live(null));
        assertEquals(List.of("vibecore:shops/farm", "vibecore:shops/farm/diamond"),
                documents.keySet().stream().map(Identifier::toString).toList());
        MenuDefinition menu = asMenu(documents.get(new Identifier("vibecore", "shops/farm")), new Identifier("vibecore", "shops/farm")).orThrow();
        MenuItem entry = menu.pages().entries().getFirst();
        assertEquals(List.of("open"), types(entry, ClickChannel.LEFT));
        assertEquals(types(entry, ClickChannel.LEFT), types(entry, ClickChannel.SHIFT_RIGHT));
        assertEquals("{lang:shop.legend.choose}", entry.base().lore().getLast());

        MenuDefinition selector = asMenu(documents.get(new Identifier("vibecore", "shops/farm/diamond")),
                new Identifier("vibecore", "shops/farm/diamond")).orThrow();
        assertEquals(36, selector.size());
        assertEquals(64, selector.maxQuantity());
        MenuItem buy = selector.items().stream().filter(item -> item.key().equals("buy")).findFirst().orElseThrow();
        assertEquals(List.of("money-take", "item-give", "shop-trade", "message"), types(buy, ClickChannel.LEFT), "sound none is silent");
        assertEquals("quantity", emit(buy, ClickChannel.LEFT, 0).arguments().get("times"));
        assertEquals("Got {items:1}x {item:diamond} for {cost:500}", emit(buy, ClickChannel.LEFT, 3).arguments().get("text"));
        assertEquals(6, selector.items().stream().filter(item -> item.key().startsWith("minus-")
                || item.key().startsWith("plus-")).count());
        assertEquals("open", types(selector.items().stream().filter(item -> item.key().equals("back")).findFirst()
                .orElseThrow(), ClickChannel.LEFT).getFirst());
    }

    @Test
    void shiftMultiplierNeverExceedsTheEffectLimit() {
        Map<String, Object> document = shop(Map.of("x", entry("material", "wheat", "amount", 64, "buy", 1)));
        document.put("shift-multiplier", 16);
        ShopDefinition shop = parse(document).orThrow();
        assertEquals(16, ShopMenus.shiftMultiplier(shop, shop.entries().getFirst()), "16 x 64 = 1024 fits");
        ShopDefinition.Entry large = new ShopDefinition.Entry("x", "wheat", 64, java.math.BigDecimal.ONE, null, null,
                List.of(), null, null);
        assertTrue(ShopMenus.shiftMultiplier(shop, large) * 64 <= 2304);
    }

    @Test
    void permissionHidesAnEntryAndHubListsCategorizedShops() {
        Map<String, Object> document = shop(Map.of("x", entry("material", "wheat", "buy", 1, "permission", "shop.vip")));
        document.put("category", entry("name", "<green>Farm", "icon", "wheat", "slot", 2));
        document.put("permission", "vibecore.shop.farm");
        ShopDefinition shop = parse(document).orThrow();
        ShopCatalog catalog = ShopCatalog.compile(Map.of(shop.id(), shop), ShopDefinition.Hub.DEFAULT);
        assertEquals("vibecore:shops/hub", catalog.hub().toString());
        MenuDefinition main = asMenu(catalog.documents().get(new Identifier("vibecore", "shops/farm")),
                new Identifier("vibecore", "shops/farm")).orThrow();
        assertTrue(main.items().stream().anyMatch(item -> item.key().equals("hub")), "categorized shops link back");
        assertTrue(main.pages().entries().getFirst().visible() != null);
        MenuDefinition hub = asMenu(catalog.documents().get(catalog.hub()), catalog.hub()).orThrow();
        MenuItem listed = hub.pages().entries().getFirst();
        assertEquals("wheat", listed.base().material());
        assertTrue(listed.visible() != null, "the hub hides shops the viewer may not open");
        assertEquals("open", types(listed, ClickChannel.LEFT).getFirst());
        assertEquals(1, ShopCatalog.compile(Map.of(), ShopDefinition.Hub.DEFAULT).documents().size() + 1);
        assertNull(ShopCatalog.compile(Map.of(), ShopDefinition.Hub.DEFAULT).hub());
    }

    @Test
    void largeShopsPaginate() {
        Map<String, Object> entries = new LinkedHashMap<>();
        for (int index = 0; index < 60; index++) {
            entries.put("e" + index, entry("material", "wheat", "buy", 1));
        }
        ShopDefinition shop = parse(shop(entries)).orThrow();
        MenuDefinition menu = asMenu(ShopMenus.compile(shop, ShopMenus.Naming.live(null)).values().iterator().next(),
                new Identifier("vibecore", "shops/farm")).orThrow();
        assertEquals(3, menu.pageCount());
    }

    // ---- export and bundled examples

    @Test
    void exportRoundTripsThroughTheNormalMenuParser(@TempDir Path folder) throws IOException {
        Map<String, Object> document = shop(new LinkedHashMap<>(Map.of(
                "wheat", entry("material", "wheat", "amount", 16, "buy", 24.5, "sell", 8),
                "diamond", entry("material", "diamond", "buy", 500, "confirm", true))));
        ShopDefinition shop = parse(document).orThrow();
        Map<String, String> files = ShopExport.render(shop);
        assertEquals(List.of("shop-farm.yml", "shop-farm/diamond.yml"), List.copyOf(files.keySet()));
        assertFalse(files.get("shop-farm.yml").contains("open-command:"), "no command conflict with the live shop");

        Path menus = folder.resolve("menus");
        Result<List<String>> written = ShopExport.write(menus, files);
        assertTrue(written.isAccepted());
        for (Map.Entry<String, String> file : files.entrySet()) {
            Map<String, Object> loaded = new Yaml().load(Files.readString(menus.resolve(file.getKey())));
            Identifier id = new Identifier("vibecore", file.getKey().substring(0, file.getKey().length() - 4));
            Result<MenuDefinition> parsed = asMenu(loaded, id);
            assertTrue(parsed.isAccepted(), file.getKey() + " " + parsed.problems());
        }
        // the exported menu is the same menu the live shop gets, apart from the command
        MenuDefinition live = asMenu(ShopMenus.compile(shop, ShopMenus.Naming.export(null)).values().iterator().next(),
                new Identifier("vibecore", "shop-farm")).orThrow();
        MenuDefinition exported = asMenu(new Yaml().load(Files.readString(menus.resolve("shop-farm.yml"))),
                new Identifier("vibecore", "shop-farm")).orThrow();
        assertEquals(live.pages().entries().size(), exported.pages().entries().size());
        assertEquals(live.pages().entries().getFirst().base(), exported.pages().entries().getFirst().base());
        assertEquals(live.pages().entries().getFirst().actions(), exported.pages().entries().getFirst().actions());
    }

    @Test
    void exportNeverOverwritesAndRefusesNothingHalfWritten(@TempDir Path folder) throws IOException {
        ShopDefinition shop = farm();
        Map<String, String> files = ShopExport.render(shop);
        Path menus = folder.resolve("menus");
        Files.createDirectories(menus);
        Files.writeString(menus.resolve("shop-farm.yml"), "mine");
        Result<List<String>> refused = ShopExport.write(menus, files);
        assertFalse(refused.isAccepted());
        assertEquals("exists", refused.problems().getFirst().code());
        assertEquals("mine", Files.readString(menus.resolve("shop-farm.yml")));
        assertFalse(ShopExport.write(menus, Map.of("../escape.yml", "x")).isAccepted());
        assertFalse(Files.exists(folder.resolve("escape.yml")));
    }

    private void copyBundled(Path folder, String name) throws IOException {
        Path target = folder.resolve(name);
        Files.createDirectories(target.getParent());
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(name)) {
            Files.write(target, stream.readAllBytes());
        }
    }

    private Result<MenuCatalog> load(Path folder) {
        return MenuCatalog.load(folder, ShopTest::exists, ShopTest::stack, Set.of(), Map.<Identifier, VariableDefinition>of(),
                name -> false);
    }

    @Test
    void bundledExamplesLoadAndShopsReloadAtomically(@TempDir Path folder) throws IOException {
        for (String name : List.of("menus/paged.yml", "shops/example.yml", "shops/hub.yml")) {
            copyBundled(folder, name);
        }
        Result<MenuCatalog> loaded = load(folder);
        assertTrue(loaded.isAccepted(), loaded.problems().toString());
        MenuCatalog catalog = loaded.orThrow();
        MenuDefinition example = catalog.menu(new Identifier("vibecore", "shops/example")).orElseThrow();
        assertEquals(2, example.pageCount(), "the bundled shop has about 20 entries, so two pages");
        assertTrue(catalog.menu(new Identifier("vibecore", "shops/example/diamond")).isPresent());
        assertEquals(List.of("vcshops"), catalog.menu(new Identifier("vibecore", "shops/hub")).orElseThrow().openCommands());
        assertEquals(2, catalog.menu(new Identifier("vibecore", "paged")).orElseThrow().pageCount());

        Files.writeString(folder.resolve("shops/broken.yml"), """
                schema-version: 1
                entries:
                  bad: {material: wheat, buy: -5}
                """);
        Result<MenuCatalog> invalid = load(folder);
        assertFalse(invalid.isAccepted(), "an invalid shop rejects the candidate; the caller keeps the previous catalog");
        assertEquals("shops/broken.yml: entries.bad.buy", invalid.problems().getFirst().path());
    }

    @Test
    void commandAndIdConflictsAreReported(@TempDir Path folder) throws IOException {
        copyBundled(folder, "shops/example.yml");
        Files.writeString(folder.resolve("shops/second.yml"), """
                schema-version: 1
                open-command: [vcfarmshop]
                entries:
                  a: {material: wheat, buy: 1}
                """);
        Files.createDirectories(folder.resolve("menus/shops"));
        Files.writeString(folder.resolve("menus/shops/second.yml"), "schema-version: 1\ntitle: x\n");
        Result<MenuCatalog> result = load(folder);
        assertFalse(result.isAccepted());
        List<String> codes = result.problems().stream().map(Problem::code).toList();
        assertTrue(codes.contains("duplicate-id"), result.problems().toString());
        Files.delete(folder.resolve("menus/shops/second.yml"));
        List<String> remaining = load(folder).problems().stream().map(Problem::code).toList();
        assertEquals(List.of("open-command"), remaining, "two shops may not claim the same command");
    }

    @Test
    void everyLangKeyUsedByGeneratedMenusIsBundledInBothLanguages() throws IOException {
        Map<String, Object> entries = new LinkedHashMap<>();
        entries.put("a", entry("material", "wheat", "amount", 16, "buy", 5, "sell", 2, "confirm", true));
        entries.put("b", entry("material", "wheat", "buy", 5, "sell", 2));
        Map<String, Object> document = shop(entries);
        document.put("category", entry("name", "n", "icon", "wheat"));
        ShopDefinition shop = parse(document).orThrow();
        ShopCatalog catalog = ShopCatalog.compile(Map.of(shop.id(), shop), ShopDefinition.Hub.DEFAULT);
        String all = catalog.documents().values().toString() + shop.title();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[{]lang:(shop[.][a-z0-9.-]+)").matcher(all);
        Set<String> used = new java.util.TreeSet<>();
        while (matcher.find()) {
            used.add(matcher.group(1));
        }
        assertTrue(used.size() > 15, used.toString());
        for (String locale : List.of("en", "tr")) {
            try (InputStream stream = getClass().getClassLoader().getResourceAsStream("lang/" + locale + ".yml")) {
                Map<String, Object> lang = new Yaml().load(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                for (String key : used) {
                    Object value = lang;
                    for (String part : key.split("[.]")) {
                        value = value instanceof Map<?, ?> map ? map.get(part) : null;
                    }
                    assertTrue(value instanceof String, locale + " is missing " + key);
                }
            }
        }
    }

    @Test
    void exportOfTheBundledShopDoesNotClashWithTheBundledMenus(@TempDir Path folder) throws IOException {
        for (String name : List.of("menus/paged.yml", "shops/example.yml")) {
            copyBundled(folder, name);
        }
        Files.createDirectories(folder.resolve("menus"));
        Files.writeString(folder.resolve("menus/example.yml"), "schema-version: 1\ntitle: mine\n");
        MenuCatalog catalog = load(folder).orThrow();
        ShopDefinition example = catalog.shopCatalog().shops().get(new Identifier("vibecore", "example"));
        Result<List<String>> written = ShopExport.write(folder.resolve("menus"),
                ShopExport.render(example));
        assertTrue(written.isAccepted(), written.problems().toString());
        assertTrue(Files.exists(folder.resolve("menus/shop-example.yml")));
        assertTrue(Files.exists(folder.resolve("menus/shop-example/diamond.yml")));
        Files.delete(folder.resolve("shops/example.yml"));
        assertTrue(load(folder).isAccepted(), "the exported copy loads once the shop file is gone");
    }

    @Test
    void backgroundsAndModelsReachTheGeneratedMenus() {
        Map<String, Object> entries = new LinkedHashMap<>();
        entries.put("ruby", entry("material", "emerald", "buy", 5, "model", "ruby", "confirm", true));
        Map<String, Object> document = shop(entries);
        document.put("background", "shop");
        ShopDefinition shop = parse(document).orThrow();
        assertNull(shop.filler(), "a background replaces the border");

        var documents = ShopMenus.compile(shop, ShopMenus.Naming.live(null));
        for (var generated : documents.entrySet()) {
            MenuDefinition menu = asMenu(generated.getValue(), generated.getKey()).orThrow();
            // the amount selector keeps it only when its rows match the shop's
            assertEquals(menu.size() == shop.rows() * 9 ? "shop" : null, menu.background(), menu.id().toString());
            assertEquals(Set.of("ruby"), menu.packItems());
        }
        document.put("filler", "black_stained_glass_pane");
        assertEquals("black_stained_glass_pane", parse(document).orThrow().filler());
    }

    @Test
    void theAmountSelectorOnlyTakesABackgroundDrawnForItsRows() {
        Map<String, Object> document = shop(new LinkedHashMap<>(Map.of("diamond",
                entry("material", "diamond", "buy", 500, "confirm", true))));
        document.put("background", "panel6");
        document.put("rows", 6);
        var documents = ShopMenus.compile(parse(document).orThrow(), ShopMenus.Naming.live(null));
        Identifier list = new Identifier("vibecore", "shops/farm");
        Identifier selector = new Identifier("vibecore", "shops/farm/diamond");
        assertEquals("panel6", asMenu(documents.get(list), list).orThrow().background());
        assertNull(asMenu(documents.get(selector), selector).orThrow().background());
    }

    @Test
    void unknownBackgroundsAndPackItemsRejectTheCatalog(@TempDir Path folder) throws IOException {
        Files.createDirectories(folder.resolve("menus"));
        Files.writeString(folder.resolve("menus/art.yml"), "schema-version: 1\ntitle: A\nbackground: nothing\n"
                + "items:\n  a: {slot: 0, material: stone, model: ghost}\n  b: {slot: 1, material: stone, "
                + "model: invisible, hide-tooltip: true}\n");
        var result = MenuCatalog.load(folder, ShopTest::exists, Set.of(), Map.of());
        List<String> codes = result.problems().stream().map(Problem::code).toList();
        assertEquals(List.of("unknown-background", "unknown-pack-item"), codes, result.problems().toString());

        Files.createDirectories(folder.resolve("assets"));
        Files.writeString(folder.resolve("assets/pack.yml"),
                "schema-version: 1\nbackgrounds:\n  nothing: {rows: 3}\n");
        Files.writeString(folder.resolve("menus/art.yml"),
                "schema-version: 1\ntitle: A\nbackground: nothing\n");
        assertTrue(MenuCatalog.load(folder, ShopTest::exists, Set.of(), Map.of()).isAccepted());
    }
}
