package com.siberanka.vibecore.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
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
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.Yaml;

/** The {@code limit} and {@code stock} keys of shop entries, and what they compile into. */
class ShopLimitsTest {

    private static final Identifier FARM = new Identifier("vibecore", "farm");

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((String) pairs[index], pairs[index + 1]);
        }
        return map;
    }

    private static Map<String, Object> shop(Map<String, Object> entries) {
        return map("schema-version", 1, "title", "Farm {page}/{pages}", "entries", entries);
    }

    private static Result<ShopDefinition> parse(Map<String, Object> entry) {
        return ShopParser.parse(FARM, shop(map("wheat", entry)), key -> true, key -> 64);
    }

    private static Map<String, Object> wheat(Object... extra) {
        Map<String, Object> entry = map("material", "wheat", "amount", 16, "buy", 24, "sell", 8);
        for (int index = 0; index < extra.length; index += 2) {
            entry.put((String) extra[index], extra[index + 1]);
        }
        return entry;
    }

    private static List<String> paths(Result<?> result) {
        return result.problems().stream().map(Problem::path).toList();
    }

    // ---- parsing

    @Test
    void parsesLimitsAndStock() {
        ShopDefinition shop = parse(wheat("limit", map("amount", 64, "per", "week", "scope", "server", "sells", true),
                "stock", map("amount", 500, "restock", "6h"))).orThrow();
        ShopDefinition.Entry entry = shop.entries().getFirst();
        assertEquals(new ShopDefinition.Limit(64, QuotaPeriod.WEEK, false, true), entry.limit());
        assertEquals(new ShopDefinition.Stock(500, Duration.ofHours(6)), entry.stock());
        List<QuotaSpec> quotas = shop.quotas();
        assertEquals(List.of(QuotaSpec.Kind.STOCK, QuotaSpec.Kind.BUY_LIMIT, QuotaSpec.Kind.SELL_LIMIT),
                quotas.stream().map(QuotaSpec::kind).toList());
        assertEquals("vibecore-generated:shop/farm/wheat/stock", quotas.get(0).key().toString());
        assertEquals("vibecore-generated:shop/farm/wheat/buy", quotas.get(1).key().toString());
        assertEquals("vibecore-generated:shop/farm/wheat/sell", quotas.get(2).key().toString());
        assertFalse(quotas.get(0).perPlayer(), "stock is shared");
        assertFalse(quotas.get(1).perPlayer());
        assertEquals(QuotaPeriod.interval(Duration.ofHours(6)), quotas.get(0).period());

        ShopDefinition defaults = parse(wheat("limit", map("amount", 3), "stock", map("amount", 9))).orThrow();
        assertEquals(new ShopDefinition.Limit(3, QuotaPeriod.DAY, true, false), defaults.entries().getFirst().limit(),
                "a limit is per player and per day unless said otherwise");
        assertEquals(QuotaPeriod.FOREVER, defaults.quotas().getFirst().period(), "stock without restock never refills");
        assertTrue(parse(wheat()).orThrow().quotas().isEmpty());
    }

    @Test
    void rejectsBadLimitsAndStockWithPaths() {
        assertEquals(List.of("entries.wheat.limit.amount"), paths(parse(wheat("limit", map("per", "day")))));
        assertEquals(List.of("entries.wheat.limit.amount"), paths(parse(wheat("limit", map("amount", 0)))));
        assertEquals(List.of("entries.wheat.limit.amount"), paths(parse(wheat("limit", map("amount", 1_000_001)))));
        assertEquals(List.of("entries.wheat.limit.per"), paths(parse(wheat("limit", map("amount", 1, "per", "month")))));
        assertEquals(List.of("entries.wheat.limit.per"), paths(parse(wheat("limit", map("amount", 1, "per", "6h")))));
        assertEquals(List.of("entries.wheat.limit.scope"), paths(parse(wheat("limit", map("amount", 1, "scope", "team")))));
        assertEquals(List.of("entries.wheat.limit.sells"), paths(parse(wheat("limit", map("amount", 1, "sells", "yes")))));
        assertEquals(List.of("entries.wheat.limit.extra"), paths(parse(wheat("limit", map("amount", 1, "extra", 1)))));
        assertEquals(List.of("entries.wheat.limit"), paths(parse(wheat("limit", 5))));
        assertEquals(List.of("entries.wheat.stock.amount"), paths(parse(wheat("stock", map("restock", "1h")))));
        assertEquals(List.of("entries.wheat.stock.restock"), paths(parse(wheat("stock", map("amount", 5, "restock", "soon")))));
        assertEquals(List.of("entries.wheat.stock.restock"), paths(parse(wheat("stock", map("amount", 5, "restock", "10s")))));
        assertEquals(List.of("entries.wheat.stock.restock"), paths(parse(wheat("stock", map("amount", 5, "restock", 6)))));
        assertEquals(List.of("entries.wheat.stock"), paths(parse(wheat("stock", "lots"))));
    }

    @Test
    void aLimitOrStockNeedsThePriceItCounts() {
        Map<String, Object> sellOnly = map("material", "wheat", "sell", 5);
        sellOnly.put("limit", map("amount", 5));
        assertEquals(List.of("entries.wheat.limit.amount"), paths(parse(sellOnly)), "buy limit without a buy price");
        sellOnly.put("limit", map("amount", 5, "sells", true));
        assertTrue(parse(sellOnly).isAccepted(), "a sell-only entry can limit its sales");
        assertEquals(List.of(QuotaSpec.Kind.SELL_LIMIT), parse(sellOnly).orThrow().quotas().stream().map(QuotaSpec::kind).toList());
        sellOnly.put("limit", null);
        sellOnly.remove("limit");
        sellOnly.put("stock", map("amount", 5));
        assertEquals(List.of("entries.wheat.stock.amount"), paths(parse(sellOnly)), "stock counts purchases");
        Map<String, Object> buyOnly = map("material", "wheat", "buy", 5, "limit", map("amount", 5, "sells", true));
        assertEquals(List.of("entries.wheat.limit.sells"), paths(parse(buyOnly)), "no sell price to limit");
    }

    @Test
    void aTooLongNameCannotStoreItsCounter() {
        Identifier longShop = new Identifier("vibecore", "a".repeat(100));
        Map<String, Object> entries = map("e".repeat(32), wheat("limit", map("amount", 1)));
        Result<ShopDefinition> result = ShopParser.parse(longShop, shop(entries), key -> true, key -> 64);
        assertFalse(result.isAccepted());
        assertEquals("too-long", result.problems().getFirst().code());
    }

    // ---- compiled menus

    private static MenuDefinition menuOf(ShopDefinition shop, Identifier id) {
        Map<Identifier, Map<String, Object>> documents = ShopMenus.compile(shop, ShopMenus.Naming.live(null));
        Result<MenuDefinition> menu = MenuParser.parse(id, documents.get(id), key -> true);
        assertTrue(menu.isAccepted(), menu.problems().toString());
        return menu.orThrow();
    }

    private static List<String> types(MenuItem item, ClickChannel channel) {
        return item.actionsFor(channel).stream().map(action -> ((Action.Emit) action).type()).toList();
    }

    private static ShopDefinition limited() {
        return parse(wheat("limit", map("amount", 64, "per", "day"), "stock", map("amount", 500, "restock", "6h"))).orThrow();
    }

    @Test
    void limitedEntriesRefuseThroughQuotaEffectsAndShowWhatIsLeft() {
        MenuItem wheat = menuOf(limited(), new Identifier("vibecore", "shops/farm")).pages().entries().getFirst();
        assertEquals(List.of("quota", "quota", "money-take", "item-give", "shop-trade", "sound", "message"),
                types(wheat, ClickChannel.LEFT));
        Action.Emit stock = (Action.Emit) wheat.actionsFor(ClickChannel.LEFT).get(0);
        Action.Emit limit = (Action.Emit) wheat.actionsFor(ClickChannel.LEFT).get(1);
        assertEquals("vibecore-generated:shop/farm/wheat/stock", stock.arguments().get("key"));
        assertEquals("vibecore-generated:shop/farm/wheat/buy", limit.arguments().get("key"));
        assertEquals("1", limit.arguments().get("amount"));
        Action.Emit shift = (Action.Emit) wheat.actionsFor(ClickChannel.SHIFT_LEFT).get(1);
        assertEquals("4", shift.arguments().get("amount"), "a shift click uses four bundles of the limit");
        assertTrue(wheat.base().lore().contains("{lang:shop.lore.stock|farm/wheat/stock}"), wheat.base().lore().toString());
        assertTrue(wheat.base().lore().contains("{lang:shop.lore.limit|farm/wheat/buy}"));
        assertEquals(List.of("item-take", "money-give", "shop-trade", "sound", "message"), types(wheat, ClickChannel.RIGHT),
                "selling is not limited unless the limit says sells");
        assertFalse(types(wheat, ClickChannel.SHIFT_RIGHT).isEmpty(), "sell everything stays for an unlimited sale");
        // states: buy side ok/short/blocked x sell side ok/short, minus the plain one
        assertEquals(5, wheat.states().size());
    }

    @Test
    void aLimitedSaleHasNoSellEverythingAndItsOwnCounter() {
        ShopDefinition shop = parse(wheat("limit", map("amount", 10, "sells", true))).orThrow();
        MenuItem wheat = menuOf(shop, new Identifier("vibecore", "shops/farm")).pages().entries().getFirst();
        assertTrue(wheat.actionsFor(ClickChannel.SHIFT_RIGHT).isEmpty(), "how many bundles go is not known up front");
        assertFalse(wheat.base().lore().contains("{lang:shop.legend.sell-all}"));
        Action.Emit sell = (Action.Emit) wheat.actionsFor(ClickChannel.RIGHT).getFirst();
        assertEquals("vibecore-generated:shop/farm/wheat/sell", sell.arguments().get("key"));
        assertTrue(wheat.base().lore().contains("{lang:shop.lore.sell-limit|farm/wheat/sell}"));
    }

    @Test
    void stateConditionsAreMutuallyExclusiveAndExhaustive() {
        MenuItem wheat = menuOf(limited(), new Identifier("vibecore", "shops/farm")).pages().entries().getFirst();
        List<String> lores = wheat.states().stream().map(state -> state.look().lore().get(0) + state.look().lore().get(1)).toList();
        assertEquals(lores.size(), new TreeSet<>(lores).size(), "each combination has its own text");
        assertTrue(lores.stream().anyMatch(text -> text.contains("buy-blocked")));
        assertTrue(lores.stream().anyMatch(text -> text.contains("buy-short")));
        assertTrue(lores.stream().anyMatch(text -> text.contains("sell-none")));
    }

    @Test
    void selectorButtonsScaleTheirChecksWithTheQuantity() {
        ShopDefinition shop = parse(wheat("confirm", true, "limit", map("amount", 64, "sells", true),
                "stock", map("amount", 500))).orThrow();
        Identifier id = new Identifier("vibecore", "shops/farm/wheat");
        MenuDefinition selector = menuOf(shop, id);
        MenuItem buy = selector.items().stream().filter(item -> item.key().equals("buy")).findFirst().orElseThrow();
        assertEquals(List.of("quota", "quota", "money-take", "item-give", "shop-trade", "sound", "message"),
                types(buy, ClickChannel.LEFT));
        assertEquals("quantity", ((Action.Emit) buy.actionsFor(ClickChannel.LEFT).get(0)).arguments().get("times"));
        assertEquals(2, buy.states().size(), "blocked and short of money");
        String when = buy.states().get(1).when().toString();
        assertTrue(when.contains("times=quantity"), "the money check uses the total price: " + when);
        assertTrue(buy.states().get(0).when().toString().contains("quota"), buy.states().get(0).when().toString());
        MenuItem sell = selector.items().stream().filter(item -> item.key().equals("sell")).findFirst().orElseThrow();
        assertEquals(2, sell.states().size());
        assertTrue(sell.states().get(1).when().toString().contains("times=quantity"));
        MenuItem back = selector.items().stream().filter(item -> item.key().equals("back")).findFirst().orElseThrow();
        Action.Emit open = (Action.Emit) back.actionsFor(ClickChannel.LEFT).getFirst();
        assertEquals("return", open.arguments().get("page"), "back reopens the shop on the page it was opened from");
        assertEquals("vibecore:shops/farm", open.arguments().get("menu"));

        ShopDefinition plain = parse(wheat("confirm", true)).orThrow();
        MenuItem plainBuy = menuOf(plain, id).items().stream().filter(item -> item.key().equals("buy")).findFirst().orElseThrow();
        assertEquals(1, plainBuy.states().size(), "without limits only the affordability state remains");
    }

    @Test
    void anExportKeepsNoLimitsAndAHubReturnsToItsPage() {
        ShopDefinition shop = limited();
        for (String text : ShopExport.render(shop).values()) {
            assertFalse(text.contains("quota"), "limits belong to the shop file");
            assertFalse(text.contains("vibecore-generated"));
        }
        Map<Identifier, Map<String, Object>> documents = ShopMenus.compile(shop,
                ShopMenus.Naming.live(new Identifier("vibecore", "shops/hub")));
        String main = documents.values().iterator().next().toString();
        assertTrue(main.contains("page=return"), "the hub button returns to the hub page the shop was opened from");
    }

    // ---- loading

    private void copy(Path folder, String name) throws IOException {
        Path target = folder.resolve(name);
        Files.createDirectories(target.getParent());
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(name)) {
            Files.write(target, stream.readAllBytes());
        }
    }

    private Result<MenuCatalog> load(Path folder) {
        return MenuCatalog.load(folder, key -> true, key -> 64, Set.of(), Map.<Identifier, VariableDefinition>of(), name -> false);
    }

    @Test
    void theCatalogListsEveryCounterAndMenusMayOnlyUseExistingOnes(@TempDir Path folder) throws IOException {
        Files.createDirectories(folder.resolve("shops"));
        Files.writeString(folder.resolve("shops/farm.yml"), """
                schema-version: 1
                entries:
                  wheat: {material: wheat, buy: 5, limit: {amount: 2}, stock: {amount: 10, restock: 1h}}
                """);
        Result<MenuCatalog> loaded = load(folder);
        assertTrue(loaded.isAccepted(), loaded.problems().toString());
        assertEquals(2, loaded.orThrow().shopCatalog().quotas().size());

        Files.createDirectories(folder.resolve("menus"));
        Files.writeString(folder.resolve("menus/mine.yml"), """
                schema-version: 1
                title: Mine
                rows: 3
                items:
                  buy:
                    slot: 1
                    material: stone
                    actions:
                      left:
                        - emit: {type: quota, key: "vibecore-generated:shop/farm/wheat/buy"}
                        - emit: {type: money-take, amount: 1}
                """);
        assertTrue(load(folder).isAccepted(), "a menu may use a counter that exists");
        Files.writeString(folder.resolve("menus/mine.yml"), Files.readString(folder.resolve("menus/mine.yml"))
                .replace("farm/wheat/buy", "farm/wheat/gone"));
        Result<MenuCatalog> broken = load(folder);
        assertFalse(broken.isAccepted());
        assertEquals("unknown-quota", broken.problems().getFirst().code());
        Files.writeString(folder.resolve("menus/mine.yml"), """
                schema-version: 1
                title: Mine
                rows: 3
                items:
                  buy:
                    slot: 1
                    material: stone
                    states:
                      - when: {has-quota: {key: "vibecore-generated:shop/farm/wheat/buy", amount: 2, times: quantity}}
                        material: dirt
                """);
        assertTrue(load(folder).isAccepted());
        Files.writeString(folder.resolve("menus/mine.yml"), Files.readString(folder.resolve("menus/mine.yml"))
                .replace("generated:shop/farm/wheat/buy", "generated:shop/nothing/x/buy"));
        assertEquals("unknown-quota", load(folder).problems().getFirst().code());
    }

    @Test
    void theBundledExampleShopShowsLimitsAndStock(@TempDir Path folder) throws IOException {
        copy(folder, "shops/example.yml");
        copy(folder, "shops/hub.yml");
        Result<MenuCatalog> loaded = load(folder);
        assertTrue(loaded.isAccepted(), loaded.problems().toString());
        assertNotNull(loaded.orThrow().shopCatalog().quotas());
        List<QuotaSpec> quotas = loaded.orThrow().shopCatalog().quotas();
        assertTrue(quotas.stream().anyMatch(spec -> spec.kind() == QuotaSpec.Kind.BUY_LIMIT));
        assertTrue(quotas.stream().anyMatch(spec -> spec.kind() == QuotaSpec.Kind.STOCK
                && spec.period().kind() == QuotaPeriod.Kind.INTERVAL));
        assertNull(quotas.stream().filter(spec -> spec.amount() < 1).findAny().orElse(null));
    }

    @Test
    void everyLangKeyOfLimitedShopsIsBundledInBothLanguages() throws IOException {
        Map<String, Object> entries = map("a", wheat("confirm", true, "limit", map("amount", 5, "sells", true),
                "stock", map("amount", 9, "restock", "1h")), "b", wheat("limit", map("amount", 3)));
        ShopDefinition shop = ShopParser.parse(FARM, shop(entries), key -> true, key -> 64).orThrow();
        ShopCatalog catalog = ShopCatalog.compile(Map.of(shop.id(), shop), ShopDefinition.Hub.DEFAULT);
        String all = catalog.documents().values().toString();
        Matcher matcher = Pattern.compile("[{]lang:(shop[.][a-z0-9.-]+)").matcher(all);
        Set<String> used = new TreeSet<>(Set.of("shop.quota.reset", "shop.msg.out-of-stock", "shop.msg.limit-buy",
                "shop.msg.limit-sell", "shop.msg.limit-failed"));
        while (matcher.find()) {
            used.add(matcher.group(1));
        }
        assertTrue(used.contains("shop.lore.stock") && used.contains("shop.lore.limit")
                && used.contains("shop.lore.sell-limit") && used.contains("shop.select.buy-blocked"), used.toString());
        for (String locale : List.of("en", "tr")) {
            try (InputStream stream = getClass().getClassLoader().getResourceAsStream("lang/" + locale + ".yml")) {
                Map<String, Object> lang = new Yaml().load(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
                for (String key : used) {
                    Object value = lang;
                    for (String part : key.split("[.]")) {
                        value = value instanceof Map<?, ?> section ? section.get(part) : null;
                    }
                    assertTrue(value instanceof String, locale + " is missing " + key);
                }
                for (String key : List.of("shopcmd.log-header", "shopcmd.log-entry", "shopcmd.log-empty", "shopcmd.log-limit")) {
                    Object value = lang;
                    for (String part : key.split("[.]")) {
                        value = value instanceof Map<?, ?> section ? section.get(part) : null;
                    }
                    assertTrue(value instanceof String, locale + " is missing " + key);
                }
            }
        }
    }
}
