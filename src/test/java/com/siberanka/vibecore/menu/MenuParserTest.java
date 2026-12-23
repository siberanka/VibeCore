package com.siberanka.vibecore.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.project.Identifier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MenuParserTest {

    private static final Identifier SHOP = new Identifier("vibecore", "shop");
    private static final Set<String> MATERIALS = Set.of("gold_ingot", "barrier", "diamond");

    private static Map<String, Object> shop() {
        Map<String, Object> coin = new LinkedHashMap<>();
        coin.put("slots", List.of(11, 12));
        coin.put("material", "gold_ingot");
        coin.put("name", "<yellow>Coin");
        coin.put("lore", List.of("<gray>Costs 10"));
        coin.put("states", List.of(Map.of(
                "when", Map.of("compare", Map.of("left", Map.of("var", "coins"), "op", "<", "right", 10)),
                "material", "barrier", "name", "<red>Too expensive")));
        coin.put("actions", Map.of("left", List.of(Map.of("add", Map.of("var", "coins", "amount", -10)))));
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", "<gold>Shop");
        document.put("rows", 3);
        document.put("permission", "vibecore.menu.shop");
        document.put("items", Map.of("coin", coin, "info", Map.of("slot", 4, "material", "diamond")));
        return document;
    }

    private static Result<MenuDefinition> parse(Map<String, Object> document) {
        return MenuParser.parse(SHOP, document, MATERIALS::contains);
    }

    private static List<String> paths(Result<?> result) {
        return result.problems().stream().map(Problem::path).toList();
    }

    @Test
    void parsesCompleteMenu() {
        MenuDefinition menu = parse(shop()).orThrow();
        assertEquals(27, menu.size());
        assertEquals("vibecore.menu.shop", menu.permissionNode().orElseThrow());
        MenuItem coin = menu.bySlot().get(12);
        assertEquals("coin", coin.key());
        assertEquals(1, coin.actionsFor(ClickChannel.LEFT).size());
        assertTrue(coin.actionsFor(ClickChannel.RIGHT).isEmpty());
        assertEquals("diamond", menu.bySlot().get(4).base().material());
    }

    @Test
    void statesInheritEmptyFieldsFromBase() {
        MenuItem coin = parse(shop()).orThrow().bySlot().get(11);
        ItemLook state = coin.states().getFirst().look();
        assertNull(state.lore());
        ItemLook shown = state.over(coin.base());
        assertEquals("barrier", shown.material());
        assertEquals("<red>Too expensive", shown.name());
        assertEquals(List.of("<gray>Costs 10"), shown.lore());
        assertEquals(1, shown.amount());
    }

    @Test
    void reportsEveryDefectWithItsPath() {
        Map<String, Object> document = shop();
        document.put("rows", 9);
        document.put("permission", "Bad Permission");
        document.put("colour", "red");
        document.put("items", Map.of(
                "a", Map.of("slot", 4, "material", "diamond"),
                "b", Map.of("slot", 4, "material", "dirt_block"),
                "c", Map.of("slots", List.of(99), "material", "diamond"),
                "d", Map.of("slot", 1, "material", "diamond", "amount", 500, "actions", Map.of("drop", List.of())),
                "e", Map.of("slot", 2, "slots", List.of(3), "material", "diamond")));

        Result<MenuDefinition> result = parse(document);

        assertFalse(result.isAccepted());
        assertTrue(paths(result).containsAll(List.of("rows", "permission", "colour", "items.b.material",
                "items.d.amount", "items.d.actions.drop", "items.e")), paths(result).toString());
    }

    @Test
    void slotConflictsAreRejected() {
        Map<String, Object> document = shop();
        document.put("items", new LinkedHashMap<>(Map.of(
                "first", Map.of("slot", 0, "material", "diamond"),
                "second", Map.of("slots", List.of(1, 0), "material", "diamond"))));
        Result<MenuDefinition> result = parse(document);
        assertTrue(result.problems().stream().anyMatch(problem -> problem.code().equals("slot-conflict")));
    }

    @Test
    void outOfRangeSlotDependsOnRows() {
        Map<String, Object> document = shop();
        document.put("rows", 1);
        assertTrue(paths(parse(document)).contains("items.coin.slots"));
    }

    @Test
    void stateNeedsCondition() {
        Map<String, Object> document = shop();
        document.put("items", Map.of("x", Map.of("slot", 0, "material", "diamond",
                "states", List.of(Map.of("material", "barrier")))));
        assertTrue(paths(parse(document)).contains("items.x.states[0].when"));
    }

    @Test
    void customLooksAreValidated() {
        String skin = java.util.Base64.getEncoder().encodeToString(
                "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/0123456789abcdef0123456789abcdef\"}}}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String foreign = java.util.Base64.getEncoder().encodeToString(
                "{\"textures\":{\"SKIN\":{\"url\":\"http://evil.example/texture/0123456789abcdef0123456789abcdef\"}}}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Map<String, Object> document = shop();
        document.put("items", Map.of(
                "coin", Map.of("slot", 0, "material", "diamond", "model", "vibecore:coin", "custom-model-data", 7),
                "me", Map.of("slot", 1, "material", "player_head", "head", "viewer"),
                "skin", Map.of("slot", 2, "material", "player_head", "head", skin)));
        MenuDefinition menu = MenuParser.parse(SHOP, document, Set.of("diamond", "player_head")::contains).orThrow();
        assertEquals("vibecore:coin", menu.bySlot().get(0).base().model());
        assertEquals(7, menu.bySlot().get(0).base().customModelData());

        document.put("items", Map.of(
                "a", Map.of("slot", 0, "material", "diamond", "model", "Not A Key", "custom-model-data", -1),
                "b", Map.of("slot", 1, "material", "player_head", "head", foreign),
                "c", Map.of("slot", 2, "material", "diamond", "head", "viewer"),
                "d", Map.of("slot", 3, "material", "player_head", "head", "Notch")));
        List<String> paths = paths(MenuParser.parse(SHOP, document, Set.of("diamond", "player_head")::contains));
        assertTrue(paths.containsAll(List.of("items.a.model", "items.a.custom-model-data", "items.b.head",
                "items.c.head", "items.d.head")), paths.toString());
    }

    @Test
    void parsesOpenCommands() {
        assertEquals(List.of(), parse(shop()).orThrow().openCommands());
        Map<String, Object> document = shop();
        document.put("open-command", "shop");
        assertEquals(List.of("shop"), parse(document).orThrow().openCommands());
        document.put("open-command", List.of("shop", "market"));
        assertEquals(List.of("shop", "market"), parse(document).orThrow().openCommands());
    }

    @Test
    void rejectsBadOpenCommands() {
        for (Object bad : new Object[] {"/shop", "Shop", "a".repeat(33), 5, List.of("shop", "shop"),
                List.of("ok", "bad name"), List.of("a", "b", "c", "d", "e", "f", "g", "h", "i")}) {
            Map<String, Object> document = shop();
            document.put("open-command", bad);
            Result<MenuDefinition> result = parse(document);
            assertFalse(result.isAccepted(), String.valueOf(bad));
            assertTrue(paths(result).contains("open-command"));
        }
    }

    @Test
    void futureSchemaIsRejected() {
        Map<String, Object> document = shop();
        document.put("schema-version", 2);
        assertEquals("future-version", parse(document).problems().getFirst().code());
    }
    @Test
    void proxyAndLinkEffectsAcceptOnlyPlainValues() {
        for (String good : java.util.List.of("{type: connect, server: lobby-1}",
                "{type: link, url: \"https://store.example.com/x?a=1\", text: Store}")) {
            assertTrue(effect(good).isEmpty(), good);
        }
        for (String bad : java.util.List.of("{type: connect, server: \"a b\"}", "{type: connect}",
                "{type: link, url: \"http://example.com\", text: x}",
                "{type: link, url: \"https://user@example.com\", text: x}",
                "{type: link, url: \"https://{arg1}\", text: x}", "{type: link, url: \"https://example.com\"}")) {
            assertFalse(effect(bad).isEmpty(), bad);
        }
    }

    private static java.util.List<com.siberanka.vibecore.core.validation.Problem> effect(String emit) {
        var yaml = new org.bukkit.configuration.file.YamlConfiguration();
        try {
            yaml.loadFromString("e: " + emit);
        } catch (org.bukkit.configuration.InvalidConfigurationException invalid) {
            throw new AssertionError(invalid);
        }
        java.util.Map<String, String> arguments = new java.util.LinkedHashMap<>();
        var section = yaml.getConfigurationSection("e");
        section.getKeys(false).stream().filter(key -> !key.equals("type"))
                .forEach(key -> arguments.put(key, section.getString(key)));
        return MenuEffect.validate("x", java.util.List.of(
                new com.siberanka.vibecore.logic.Action.Emit(section.getString("type"), arguments)));
    }

}
