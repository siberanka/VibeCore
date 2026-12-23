package com.siberanka.vibecore.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.config.SettingsParser;
import com.siberanka.vibecore.hologram.HologramCatalog;
import com.siberanka.vibecore.hud.HudCatalog;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.menu.MenuCatalog;
import com.siberanka.vibecore.menu.MenuPlaceholders;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import com.siberanka.vibecore.world.InventoryModel;
import com.siberanka.vibecore.world.TransactionPlan;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShopCurrencyTest {
    private static final Identifier SHOP = new Identifier("vibecore", "tokens");
    private static final Map<String, ShopCurrency> CURRENCIES = SettingsParser.parse(Map.of(
            "config-version", 1, "shop", Map.of("currencies", Map.of(
                    "tokens", Map.of("name", "Tokens", "backing", "variable:vibecore:tokens",
                            "format", Map.of("symbol", "T ", "decimals", 0)),
                    "gems", Map.of("backing", "item:emerald", "exact-name", "Gem")))))
            .orThrow().shop().currencies();

    @TempDir
    Path dataFolder;

    @Test
    void bundledTokensLoadThroughGeneratedMenusWithLocalizedFormatting() throws IOException {
        Path shop = dataFolder.resolve("shops/tokens.yml");
        Files.createDirectories(shop.getParent());
        try (var input = getClass().getResourceAsStream("/examples/shops/tokens.yml")) {
            Files.copy(input, shop);
        }
        var variable = tokens("persistent-player");
        var catalog = MenuCatalog.load(dataFolder, key -> true, key -> 64, Set.of(),
                Map.of(variable.key(), variable), key -> false, CURRENCIES).orThrow();
        var definition = catalog.shopCatalog().shops().get(SHOP);
        assertEquals("tokens", definition.entries().getFirst().currency());
        assertEquals(2, catalog.menus().size());
        var context = new MenuPlaceholders.Context(1, 1, 3, "tr", key -> null, key -> key, key -> "", CURRENCIES);
        assertEquals("Tokens T 1.200 1.200", MenuPlaceholders.expand(
                "{currency:tokens} {cost:400/tokens} {items:400}", context));
    }

    @Test
    void rejectsUnknownCurrencyWrongScopeAndFractionalItemPrice() throws IOException {
        Path shop = dataFolder.resolve("shops/tokens.yml");
        Files.createDirectories(shop.getParent());
        Files.writeString(shop, """
                schema-version: 1
                currency: unknown
                entries:
                  apple: {material: apple, currency: gems, buy: 0.25}
                  bread: {material: bread, currency: nope, buy: 1}
                """);
        var variable = tokens("session");
        var result = MenuCatalog.load(dataFolder, key -> true, key -> 64, Set.of(),
                Map.of(variable.key(), variable), key -> false, CURRENCIES);
        var paths = result.problems().stream().map(problem -> problem.path()).toList();
        assertTrue(paths.contains("config.yml: shop.currencies.tokens.backing"));
        assertTrue(paths.contains("shops/tokens.yml: currency"));
        assertTrue(paths.contains("shops/tokens.yml: entries.apple.buy"));
        assertTrue(paths.contains("shops/tokens.yml: entries.bread.currency"), paths.toString());
    }

    @Test
    void groupsSellAllPayoutsByCurrencyAndSharesInventorySnapshot() {
        var model = new InventoryModel(List.of(
                new InventoryModel.Slot("apple", 7, true),
                new InventoryModel.Slot("wheat", 6, true)), key -> 64);
        var plan = TransactionPlan.of(List.of(sale("apple", "tokens", "3", "4"),
                sale("apple", "tokens", "3", "4"), sale("wheat", "vault", "0.33", "4")))
                .resolveSales(model, id -> id.equals("tokens") ? 0 : 2).orThrow();
        assertEquals(Map.of("apple", 7, "wheat", 4), plan.itemTake());
        assertEquals(new BigDecimal("7"), plan.payment("tokens").give());
        assertEquals(new BigDecimal("0.44"), plan.payment("vault").give());
        assertTrue(plan.applyTo(model).isEmpty());
        assertEquals(0, model.count("apple"));
    }

    @Test
    void storeRestoresUnsetBalancesAndRejectsAWholeInvalidBatch() {
        var variable = tokens("persistent-player");
        var store = VariableStore.create(List.of(variable), 1).orThrow();
        var player = VariableContext.player(UUID.randomUUID());
        var snapshot = store.snapshot(variable.key(), player).orThrow();
        var debit = new VariableStore.Write(variable.key(), player, VariableValue.number(7));
        var invalid = new VariableStore.Write(variable.key(), player, VariableValue.number(-1));
        assertFalse(store.applyAll(List.of(debit, invalid)).isAccepted());
        assertEquals(VariableValue.number(10), store.get(variable.key(), player).orThrow());
        assertTrue(store.applyAll(List.of(debit)).isAccepted());
        assertTrue(store.applyAll(List.of(snapshot)).isAccepted());
        assertEquals(snapshot, store.snapshot(variable.key(), player).orThrow());
    }

    @Test
    void undeclaredCurrenciesInHudAndHologramConditionsNameTheFile() throws IOException {
        write("huds/money.yml", """
                schema-version: 1
                when: {not: {has-money: {amount: 1, currency: nope}}}
                actionbar: hi
                """);
        write("holograms/money.yml", """
                schema-version: 1
                visible: {has-money: {amount: 1, currency: nope}}
                slides:
                  - lines: [hi]
                """);
        var hud = HudCatalog.load(dataFolder, Map.of(), key -> true, CURRENCIES.keySet()).problems();
        var hologram = HologramCatalog.load(dataFolder, Map.of(), CURRENCIES.keySet()).problems();
        assertEquals(List.of("huds/money.yml: when:unknown-currency"),
                hud.stream().map(problem -> problem.path() + ":" + problem.code()).toList());
        assertEquals(List.of("holograms/money.yml: visible:unknown-currency"),
                hologram.stream().map(problem -> problem.path() + ":" + problem.code()).toList());
    }

    @Test
    void undeclaredCurrenciesInMenuConditionsAreRefused() throws IOException {
        write("menus/money.yml", """
                schema-version: 1
                title: Money
                rows: 1
                open-condition: {has-money: {amount: 1, currency: nope}}
                items:
                  a: {slot: 0, material: stone}
                """);
        var result = MenuCatalog.load(dataFolder, key -> true, key -> 64, Set.of(), Map.of(), key -> false, Map.of());
        assertEquals(List.of("unknown-currency"), result.problems().stream().map(problem -> problem.code()).toList());
    }

    private void write(String path, String content) throws IOException {
        Path file = dataFolder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static VariableDefinition tokens(String scope) {
        return VariableDefinition.read(Map.of("key", "tokens", "type", "number",
                "scope", scope, "default", 10, "min", 0, "max", 100)).orThrow();
    }

    private static Action.Emit sale(String material, String currency, String price, String max) {
        return new Action.Emit("sell-all", Map.of("material", material, "currency", currency,
                "amount", "3", "price", price, "max", max));
    }
}
