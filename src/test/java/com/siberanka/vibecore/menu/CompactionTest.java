package com.siberanka.vibecore.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.project.Identifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Per-viewer compaction of paginated entries, quantity-aware conditions and the new open arguments. */
class CompactionTest {

    private static final Identifier ID = new Identifier("vibecore", "paged");

    private static MenuDefinition menu(int entries, String slots) {
        Map<String, Object> list = new LinkedHashMap<>();
        for (int index = 0; index < entries; index++) {
            list.put("e" + index, new LinkedHashMap<>(Map.of("material", "stone")));
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", "Paged {page}/{pages}");
        document.put("rows", 4);
        document.put("pages", new LinkedHashMap<>(Map.of("slots", slots, "entries", list)));
        Result<MenuDefinition> parsed = MenuParser.parse(ID, document, key -> true);
        assertTrue(parsed.isAccepted(), parsed.problems().toString());
        return parsed.orThrow();
    }

    private static MenuSession session(MenuDefinition menu) {
        return new MenuSession(UUID.randomUUID(), menu, MenuArguments.NONE, null);
    }

    private static List<MenuItem> without(MenuDefinition menu, String... hidden) {
        List<String> gone = List.of(hidden);
        return menu.pages().entries().stream().filter(entry -> !gone.contains(entry.key())).toList();
    }

    // ---- compaction

    @Test
    void hiddenEntriesLeaveNoGapAndThePageCountFollows() {
        MenuDefinition menu = menu(6, "10-13");
        MenuSession session = session(menu);
        session.layout(menu.pages().entries());
        assertEquals(2, session.pageCount());
        assertEquals(List.of("e0", "e1", "e2", "e3"), List.of(session.item(10).key(), session.item(11).key(),
                session.item(12).key(), session.item(13).key()));

        session.layout(without(menu, "e1", "e4"));
        assertEquals(1, session.pageCount(), "four entries left fit one page");
        assertEquals(List.of("e0", "e2", "e3", "e5"), List.of(session.item(10).key(), session.item(11).key(),
                session.item(12).key(), session.item(13).key()), "the entries after a hidden one move up");
        assertFalse(session.hasNext());

        session.layout(without(menu, "e0", "e1", "e2", "e3", "e4", "e5"));
        assertEquals(1, session.pageCount(), "nothing visible still has one (empty) page");
        assertNull(session.item(10));
    }

    @Test
    void theCurrentPageStaysInsideTheShrinkingList() {
        MenuDefinition menu = menu(9, "10-13");
        MenuSession session = session(menu);
        session.layout(menu.pages().entries());
        assertEquals(3, session.pageCount());
        assertTrue(session.turn("last"));
        assertEquals(2, session.page());
        session.layout(menu.pages().entries());
        assertEquals("e8", session.item(10).key());
        session.layout(without(menu, "e5", "e6", "e7", "e8"));
        assertEquals(2, session.pageCount());
        assertEquals(1, session.page(), "a page that no longer exists falls back to the last one");
        assertEquals("e4", session.item(10).key());
        assertTrue(session.pageCountChanged(), "the title is refreshed because the count changed");
        assertFalse(session.pageCountChanged(), "and only once");
    }

    @Test
    void aClickMapsToWhatWasDrawnNotToWhatIsVisibleNow() {
        MenuDefinition menu = menu(8, "10-13");
        MenuSession session = session(menu);
        session.layout(menu.pages().entries());
        MenuItem drawn = session.item(11);
        assertEquals("e1", drawn.key());
        // the viewer lost access to e0 after the draw; the mapping of the open screen does not shift under the click,
        // so the click still finds e1 and the module re-checks its visible condition before running anything
        assertSame(drawn, session.item(11));
        session.layout(without(menu, "e0"));
        assertEquals("e2", session.item(11).key(), "after the next draw the slot shows the next entry");
    }

    @Test
    void openingOnAPageKeepsItInsideTheAvailablePages() {
        MenuDefinition menu = menu(9, "10-13");
        MenuSession session = session(menu);
        session.layout(menu.pages().entries());
        session.setPage(1);
        assertEquals(1, session.page());
        session.setPage(99);
        assertEquals(2, session.page(), "a page past the end opens the last page");
        session.setPage(-4);
        assertEquals(0, session.page());
        session.layout(menu.pages().entries());
        assertEquals("e0", session.item(10).key());
    }

    @Test
    void aSessionRemembersWhereItWasOpenedFrom() {
        MenuDefinition menu = menu(2, "10-13");
        MenuSession.Origin origin = new MenuSession.Origin(new Identifier("vibecore", "shops/farm"), 2);
        MenuSession session = new MenuSession(UUID.randomUUID(), menu, MenuArguments.NONE, origin);
        assertEquals(origin, session.origin());
        assertNull(session(menu).origin());
    }

    // ---- quantity-aware conditions

    private static Facts echo(List<Condition.Fact> asked) {
        return fact -> {
            asked.add(fact);
            return Result.accepted(true);
        };
    }

    private static MenuSession quantity(int quantity) {
        MenuSession session = session(menu(1, "10-13"));
        session.setQuantity(quantity);
        return session;
    }

    @Test
    void timesQuantityMultipliesTheAmountBeforeAskingTheWorld() {
        List<Condition.Fact> asked = new ArrayList<>();
        SessionFacts facts = new SessionFacts(quantity(16), echo(asked));
        facts.test(new Condition.Fact("money", Map.of("amount", "24.5", "times", "quantity")));
        facts.test(new Condition.Fact("item", Map.of("material", "wheat", "amount", "16", "times", "quantity")));
        facts.test(new Condition.Fact("quota", Map.of("key", "vibecore-generated:shop/a/b/c", "amount", "1", "times", "quantity")));
        facts.test(new Condition.Fact("money", Map.of("amount", "24.5")));
        assertEquals("392", asked.get(0).arguments().get("amount"));
        assertFalse(asked.get(0).arguments().containsKey("times"), "the world never sees the scaling marker");
        assertEquals("256", asked.get(1).arguments().get("amount"));
        assertEquals("16", asked.get(2).arguments().get("amount"));
        assertEquals("24.5", asked.get(3).arguments().get("amount"), "without times the amount is unchanged");
    }

    @Test
    void anOversizedTotalIsNeverAffordable() {
        List<Condition.Fact> asked = new ArrayList<>();
        SessionFacts facts = new SessionFacts(quantity(64), echo(asked));
        facts.test(new Condition.Fact("money", Map.of("amount", "99999999999", "times", "quantity")));
        facts.test(new Condition.Fact("item", Map.of("material", "wheat", "amount", "64", "times", "quantity")));
        assertEquals("999999999999", asked.get(0).arguments().get("amount"));
        assertEquals("2147483647", asked.get(1).arguments().get("amount"), "4096 items exceed what one effect may move");
    }

    @Test
    void conditionsWithTimesParseAndRejectOtherValues() {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", "t");
        document.put("rows", 3);
        document.put("items", Map.of("a", Map.of("slot", 1, "material", "stone", "states", List.of(
                Map.of("when", Map.of("has-money", Map.of("amount", 5, "times", "quantity")), "material", "dirt"),
                Map.of("when", Map.of("has-item", Map.of("material", "wheat", "amount", 2, "times", "quantity")),
                        "material", "sand")))));
        Result<MenuDefinition> parsed = MenuParser.parse(ID, document, key -> true);
        assertTrue(parsed.isAccepted(), parsed.problems().toString());
        Condition.Fact money = (Condition.Fact) parsed.orThrow().items().getFirst().states().get(0).when();
        assertEquals(Map.of("amount", "5", "times", "quantity"), money.arguments());
        Condition.Fact item = (Condition.Fact) parsed.orThrow().items().getFirst().states().get(1).when();
        assertEquals("quantity", item.arguments().get("times"));

        Map<String, Object> bad = new LinkedHashMap<>(document);
        bad.put("items", Map.of("a", Map.of("slot", 1, "material", "stone", "states", List.of(
                Map.of("when", Map.of("has-money", Map.of("amount", 5, "times", "double")), "material", "dirt")))));
        Result<MenuDefinition> rejected = MenuParser.parse(ID, bad, key -> true);
        assertFalse(rejected.isAccepted());
        assertTrue(rejected.problems().stream().map(Problem::path).anyMatch(path -> path.endsWith("times")));
        bad.put("items", Map.of("a", Map.of("slot", 1, "material", "stone", "states", List.of(
                Map.of("when", Map.of("has-money", Map.of("amount", 5, "extra", 1)), "material", "dirt")))));
        assertFalse(MenuParser.parse(ID, bad, key -> true).isAccepted());
    }

    // ---- effects

    @Test
    void quotaAndQuantityScaleTogether() {
        Action.Emit quota = new Action.Emit("quota", Map.of("key", "vibecore-generated:shop/a/b/buy", "amount", "1", "times", "quantity"));
        Action.Emit money = new Action.Emit("money-take", Map.of("amount", "24.5", "times", "quantity"));
        List<Action.Emit> scaled = QuantityScaling.scale(List.of(quota, money), 6).orThrow();
        assertEquals("6", scaled.get(0).arguments().get("amount"));
        assertEquals("147", scaled.get(1).arguments().get("amount"));
        assertFalse(scaled.get(0).arguments().containsKey("times"));
        Action.Emit plain = new Action.Emit("quota", Map.of("key", "vibecore-generated:shop/a/b/buy", "amount", "2"));
        assertEquals("2", QuantityScaling.scale(List.of(plain), 6).orThrow().getFirst().arguments().get("amount"));
    }

    private static List<Problem> validate(Action.Emit emit) {
        return MenuEffect.validate("chain", List.of(emit));
    }

    @Test
    void newEffectsAreValidated() {
        assertTrue(validate(new Action.Emit("open", Map.of("menu", "shop/main", "page", "return"))).isEmpty());
        assertTrue(validate(new Action.Emit("open", Map.of("menu", "shop/main", "page", "3"))).isEmpty());
        assertFalse(validate(new Action.Emit("open", Map.of("menu", "shop/main", "page", "0"))).isEmpty());
        assertFalse(validate(new Action.Emit("open", Map.of("menu", "shop/main", "page", "back"))).isEmpty());
        assertTrue(validate(new Action.Emit("quota", Map.of("key", "vibecore-generated:shop/a/b/buy"))).isEmpty());
        assertFalse(validate(new Action.Emit("quota", Map.of("key", "vibecore:coins"))).isEmpty(), "only generated keys");
        assertFalse(validate(new Action.Emit("quota", Map.of("key", "vibecore-generated:shop/a/b/buy", "amount", "0"))).isEmpty());
        assertFalse(validate(new Action.Emit("quota", Map.of("key", "vibecore-generated:shop/a/b/buy", "times", "x"))).isEmpty());
        assertTrue(validate(new Action.Emit("shop-trade", Map.of("shop", "farm", "entry", "wheat", "kind", "sell-all"))).isEmpty());
        assertFalse(validate(new Action.Emit("shop-trade", Map.of("shop", "farm", "entry", "wheat", "kind", "gift"))).isEmpty());
        assertFalse(validate(new Action.Emit("shop-trade", Map.of("shop", "Farm!", "entry", "wheat", "kind", "buy"))).isEmpty());
        assertTrue(MenuEffect.TRANSACTIONAL.contains("quota"));
    }

    // ---- placeholders

    @Test
    void quotaPlaceholdersExpandToTheViewersValues() {
        Map<String, String> lang = Map.of("shop.lore.limit", "Limit: {quota:left:{0}}/{quota:max:{0}} left{quota:reset:{0}}");
        MenuPlaceholders.Context context = new MenuPlaceholders.Context(1, 1, 1, "en", lang::get, key -> key, reference -> switch (reference) {
            case "left:farm/wheat/buy" -> "3";
            case "max:farm/wheat/buy" -> "5";
            case "reset:farm/wheat/buy" -> " (resets in 2h 5m)";
            default -> "?";
        });
        assertEquals("Limit: 3/5 left (resets in 2h 5m)",
                MenuPlaceholders.expand("{lang:shop.lore.limit|farm/wheat/buy}", context));
        assertEquals("a 3 b", MenuPlaceholders.expand("a {quota:left:farm/wheat/buy} b", context));
        assertEquals("{quota:other:farm/wheat/buy}", MenuPlaceholders.expand("{quota:other:farm/wheat/buy}", context),
                "only known fields are expanded");
        assertEquals("", MenuPlaceholders.expand("{quota:left:farm/wheat/buy}", MenuPlaceholders.Context.NONE));
    }
}
