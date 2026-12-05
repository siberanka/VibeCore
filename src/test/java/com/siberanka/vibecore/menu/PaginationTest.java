package com.siberanka.vibecore.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.project.Identifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PaginationTest {

    private static final Identifier ID = new Identifier("vibecore", "paged");

    private static Map<String, Object> entry(String material) {
        return new LinkedHashMap<>(Map.of("material", material));
    }

    private static Map<String, Object> document(String slots, int entries) {
        Map<String, Object> list = new LinkedHashMap<>();
        for (int index = 0; index < entries; index++) {
            list.put("e" + index, entry("stone"));
        }
        Map<String, Object> pages = new LinkedHashMap<>();
        pages.put("slots", slots);
        pages.put("entries", list);
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", "Paged {page}/{pages}");
        document.put("rows", 4);
        document.put("pages", pages);
        return document;
    }

    private static Result<MenuDefinition> parse(Map<String, Object> document) {
        return MenuParser.parse(ID, document, key -> true);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> sub(Map<String, Object> parent, String key) {
        return (Map<String, Object>) parent.get(key);
    }

    // ---- slot ranges

    @Test
    void slotRangesAcceptRangesListsAndKeepOrder() {
        List<Problem> problems = new ArrayList<>();
        assertEquals(List.of(10, 11, 12, 19, 25, 20), SlotRanges.parse("p", "10-12, 19,25,20", 36, problems));
        assertEquals(List.of(1, 3, 4, 5), SlotRanges.parse("p", List.of(1, "3-5"), 36, problems));
        assertTrue(problems.isEmpty());
    }

    @Test
    void slotRangesRejectBadInput() {
        for (Object bad : List.of("", "a-b", "12-10", "30-40", "5,5", "1-3,3", "-1", "1--2", 7, List.of(1.5))) {
            List<Problem> problems = new ArrayList<>();
            assertTrue(SlotRanges.parse("p", bad, 36, problems).isEmpty(), String.valueOf(bad));
            assertEquals(1, problems.size(), String.valueOf(bad));
        }
    }

    // ---- page math

    @Test
    void pageMath() {
        assertEquals(1, MenuPages.count(0, 14));
        assertEquals(1, MenuPages.count(14, 14));
        assertEquals(2, MenuPages.count(15, 14));
        assertEquals(3, MenuPages.count(29, 14));
        assertEquals(0, MenuPages.clamp(-4, 3));
        assertEquals(2, MenuPages.clamp(9, 3));
        assertEquals(1, MenuPages.target(0, 3, "next"));
        assertEquals(2, MenuPages.target(2, 3, "next"), "next on the last page stays");
        assertEquals(0, MenuPages.target(0, 3, "previous"), "previous on the first page stays");
        assertEquals(2, MenuPages.target(0, 3, "last"));
        assertEquals(0, MenuPages.target(2, 3, "first"));
        assertEquals(0, MenuPages.target(5, 1, "last"));
    }

    @Test
    void entriesFlowIntoRegionSlotsPageByPage() {
        MenuDefinition menu = parse(document("10-12,19-20", 7)).orThrow();
        MenuPages pages = menu.pages();
        assertEquals(5, pages.perPage());
        assertEquals(2, pages.pageCount());
        assertEquals("e0", pages.entryAt(0, 10).key());
        assertEquals("e3", pages.entryAt(0, 19).key());
        assertEquals("e5", pages.entryAt(1, 10).key());
        assertEquals("e6", pages.entryAt(1, 11).key());
        assertNull(pages.entryAt(1, 12), "the last page is only partly filled");
        assertNull(pages.entryAt(0, 4), "a slot outside the region has no entry");
        assertEquals("e5", pages.entryAt(7, 10).key(), "a stale page number is clamped");
    }

    @Test
    void emptyRegionHasOnePage() {
        MenuDefinition menu = parse(document("10-12", 0)).orThrow();
        assertEquals(1, menu.pageCount());
        assertEquals(1, new MenuDefinition(ID, "t", 1, null, null, List.of(), List.of(), List.of()).pageCount());
    }

    // ---- parser

    @Test
    void regionMustFitTheInventoryAndStaticItemsMayNotOverlapIt() {
        assertFalse(parse(document("10-40", 1)).isAccepted(), "slot 40 is outside four rows");
        Map<String, Object> overlapping = document("10-12", 1);
        overlapping.put("items", Map.of("border", Map.of("slots", List.of(11, 30), "material", "stone")));
        Result<MenuDefinition> result = parse(overlapping);
        assertFalse(result.isAccepted());
        assertEquals("slot-conflict", result.problems().getFirst().code());
        assertEquals("items.border", result.problems().getFirst().path());
    }

    @Test
    void pagesReportEveryProblemWithItsPath() {
        Map<String, Object> document = document("10-12", 0);
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("slot", 3);
        bad.put("material", "stone");
        Map<String, Object> noMaterial = new LinkedHashMap<>();
        noMaterial.put("name", "x");
        sub(sub(document, "pages"), "entries").put("slotted", bad);
        sub(sub(document, "pages"), "entries").put("plain", noMaterial);
        document.put("max-quantity", 99);
        List<String> paths = parse(document).problems().stream().map(Problem::path).toList();
        assertTrue(paths.contains("pages.entries.slotted.slot"), paths.toString());
        assertTrue(paths.contains("pages.entries.plain.material"), paths.toString());
        assertTrue(paths.contains("max-quantity"), paths.toString());
    }

    @Test
    void pagesNeedSlotsAndRejectUnknownKeysAndTooManyEntries() {
        Map<String, Object> noSlots = document("10-12", 1);
        sub(noSlots, "pages").remove("slots");
        assertEquals("missing", parse(noSlots).problems().getFirst().code());

        Map<String, Object> unknown = document("10-12", 1);
        sub(unknown, "pages").put("extra", 1);
        assertEquals("pages.extra", parse(unknown).problems().getFirst().path());

        Map<String, Object> many = document("10-12", MenuPages.MAX_ENTRIES + 1);
        assertEquals("size-limit", parse(many).problems().getFirst().code());
        assertTrue(parse(document("10-12", 100)).isAccepted());
    }

    @Test
    void pageEffectAndConditionsAreValidated() {
        List<Action> good = LogicParser.actions("a", List.of(Map.of("emit", Map.of("type", "page", "to", "next")))).orThrow();
        assertTrue(MenuEffect.validate("a", good).isEmpty());
        List<Action> bad = LogicParser.actions("a", List.of(Map.of("emit", Map.of("type", "page", "to", "sideways")))).orThrow();
        assertEquals("a[0].emit.to", MenuEffect.validate("a", bad).getFirst().path());

        Condition next = LogicParser.condition("c", Map.of("page", "has-next")).orThrow();
        assertEquals(new Condition.Fact("page", Map.of("is", "has-next")), next);
        assertTrue(LogicParser.condition("c", Map.of("not", Map.of("page", "has-previous"))).isAccepted());
        assertFalse(LogicParser.condition("c", Map.of("page", "middle")).isAccepted());
    }

    @Test
    void quantityAndTimesAreValidated() {
        assertTrue(effects("quantity", Map.of("add", -16)).isEmpty());
        assertTrue(effects("quantity", Map.of("set", 1)).isEmpty());
        assertFalse(effects("quantity", Map.of("add", 100)).isEmpty());
        assertFalse(effects("quantity", Map.of("add", 1, "set", 1)).isEmpty());
        assertFalse(effects("quantity", Map.of()).isEmpty());
        assertTrue(effects("money-take", Map.of("amount", 5, "times", "quantity")).isEmpty());
        assertFalse(effects("money-take", Map.of("amount", 5, "times", "three")).isEmpty());
        assertTrue(effects("sell-all", Map.of("material", "wheat", "amount", 16, "price", 8, "max", 2304)).isEmpty());
        assertFalse(effects("sell-all", Map.of("material", "wheat", "amount", 16, "price", -8)).isEmpty());
        assertFalse(effects("sell-all", Map.of("material", "wheat", "amount", 65, "price", 8)).isEmpty());
        assertFalse(effects("sell-all", Map.of("material", "wheat", "amount", 16, "price", 8, "max", 5000)).isEmpty());
    }

    private static List<Problem> effects(String type, Map<String, Object> arguments) {
        Map<String, Object> emit = new LinkedHashMap<>();
        emit.put("type", type);
        emit.putAll(arguments);
        Result<List<Action>> parsed = LogicParser.actions("a", List.of(Map.of("emit", emit)));
        return parsed.isAccepted() ? MenuEffect.validate("a", parsed.orThrow()) : parsed.problems();
    }

    // ---- placeholders, money format, quantity scaling

    @Test
    void placeholdersExpandPagesQuantityPricesAndLanguage() {
        Map<String, String> lang = Map.of("shop.buy", "<g>Buy {0}x for {price:{1}}</g>", "shop.page", "{page}/{pages}");
        MenuPlaceholders.Context context = new MenuPlaceholders.Context(2, 5, 3, "en", lang::get, key -> "<" + key + ">");
        assertEquals("Page 2 of 5", MenuPlaceholders.expand("Page {page} of {pages}", context));
        assertEquals("2/5", MenuPlaceholders.expand("{lang:shop.page}", context));
        assertEquals("<g>Buy 16x for 1,234.50</g>", MenuPlaceholders.expand("{lang:shop.buy|16|1234.5}", context));
        assertEquals("Total 3,703.50 for 48 <wheat> x3",
                MenuPlaceholders.expand("Total {cost:1234.5} for {items:16} {item:wheat} x{qty}", context));
        assertEquals("1.234,50", MenuPlaceholders.expand("{price:1234.5}",
                new MenuPlaceholders.Context(1, 1, 1, "tr", lang::get, key -> key)));
        assertEquals("", MenuPlaceholders.expand("{lang:shop.missing}", context));
        assertEquals("{lang:other.key}", MenuPlaceholders.expand("{lang:other.key}", context), "only shop.* keys resolve");
        assertEquals("{price:abc}", MenuPlaceholders.expand("{price:abc}", context));
    }

    @Test
    void moneyFormatGroupsPerLanguage() {
        assertEquals("1,234.50", MoneyFormat.format(new BigDecimal("1234.5"), "en"));
        assertEquals("1.234,50", MoneyFormat.format(new BigDecimal("1234.5"), "tr"));
        assertEquals("500", MoneyFormat.format(new BigDecimal("500.00"), "en"));
        assertEquals("1,000,000", MoneyFormat.format(new BigDecimal("1E+6"), "en"));
        assertEquals("0,05", MoneyFormat.format(new BigDecimal("0.05"), "tr"));
        assertEquals("12", MoneyFormat.format(new BigDecimal("12.009"), "en"), "extra decimals are cut, never rounded up");
    }

    @Test
    void quantityScalesAmountsAndRefusesOverflow() {
        List<Action.Emit> effects = List.of(
                new Action.Emit("money-take", Map.of("amount", "24.5", "times", "quantity")),
                new Action.Emit("item-give", Map.of("material", "wheat", "amount", "16", "times", "quantity")),
                new Action.Emit("message", Map.of("text", "hi")));
        List<Action.Emit> scaled = QuantityScaling.scale(effects, 3).orThrow();
        assertEquals("73.5", scaled.get(0).arguments().get("amount"));
        assertFalse(scaled.get(0).arguments().containsKey("times"));
        assertEquals("48", scaled.get(1).arguments().get("amount"));
        assertEquals(effects.get(2), scaled.get(2));
        assertFalse(QuantityScaling.scale(List.of(
                new Action.Emit("item-give", Map.of("material", "wheat", "amount", "64", "times", "quantity"))), 64).isAccepted());
        assertTrue(QuantityScaling.scale(List.of(
                new Action.Emit("money-take", Map.of("amount", "100000000", "times", "quantity"))), 64).isAccepted());
        assertFalse(QuantityScaling.scale(List.of(
                new Action.Emit("money-take", Map.of("amount", "999999999999", "times", "quantity"))), 64).isAccepted());
    }
}
