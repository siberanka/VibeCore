package com.siberanka.vibecore.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.logic.SideEffects;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableScope;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableType;
import com.siberanka.vibecore.variable.VariableValue;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Period boundaries, time zones, restock and the all-or-nothing use of limits and stock. */
class QuotaTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final Identifier SHOP = new Identifier("vibecore", "farm");
    private static final UUID ALEX = UUID.randomUUID();
    private static final UUID BEA = UUID.randomUUID();

    private static Instant at(String text) {
        return Instant.parse(text);
    }

    // ---- period boundaries

    @Test
    void aDayStartsAtLocalMidnightOfTheZone() {
        Instant late = at("2026-03-10T21:30:00Z");
        assertEquals(QuotaPeriod.DAY.window(at("2026-03-10T00:00:00Z"), UTC), QuotaPeriod.DAY.window(late, UTC));
        assertNotEquals(QuotaPeriod.DAY.window(late, UTC), QuotaPeriod.DAY.window(late, ISTANBUL),
                "21:30 UTC is already the next day in Istanbul (UTC+3)");
        assertEquals(at("2026-03-11T00:00:00Z"), QuotaPeriod.DAY.resetAt(late, UTC).orElseThrow());
        assertEquals(at("2026-03-11T21:00:00Z"), QuotaPeriod.DAY.resetAt(late, ISTANBUL).orElseThrow());
        assertEquals(QuotaPeriod.DAY.window(at("2026-03-10T23:59:59Z"), UTC) + 1,
                QuotaPeriod.DAY.window(at("2026-03-11T00:00:00Z"), UTC), "one second changes the window");
    }

    @Test
    void aWeekRunsFromMondayToMonday() {
        // 2026-03-09 is a Monday
        long monday = QuotaPeriod.WEEK.window(at("2026-03-09T00:00:00Z"), UTC);
        assertEquals(monday, QuotaPeriod.WEEK.window(at("2026-03-15T23:59:59Z"), UTC), "Sunday night is still that week");
        assertEquals(monday + 1, QuotaPeriod.WEEK.window(at("2026-03-16T00:00:00Z"), UTC));
        assertEquals(monday - 1, QuotaPeriod.WEEK.window(at("2026-03-08T23:59:59Z"), UTC),
                "the Sunday before belongs to the previous week");
        assertEquals(at("2026-03-16T00:00:00Z"), QuotaPeriod.WEEK.resetAt(at("2026-03-12T10:00:00Z"), UTC).orElseThrow());
        assertEquals(at("2026-03-15T21:00:00Z"), QuotaPeriod.WEEK.resetAt(at("2026-03-12T10:00:00Z"), ISTANBUL).orElseThrow(),
                "Monday 00:00 in Istanbul is Sunday 21:00 UTC");
        assertEquals(at("2026-03-16T00:00:00Z"), QuotaPeriod.WEEK.resetAt(at("2026-03-09T00:00:00Z"), UTC).orElseThrow());
    }

    @Test
    void daylightSavingShortensTheDayAndNeverCreatesGaps() {
        // New York springs forward on 2026-03-08: that local day has 23 hours
        Instant noon = ZonedDateTime.of(2026, 3, 8, 12, 0, 0, 0, NEW_YORK).toInstant();
        Instant reset = QuotaPeriod.DAY.resetAt(noon, NEW_YORK).orElseThrow();
        assertEquals(ZonedDateTime.of(2026, 3, 9, 0, 0, 0, 0, NEW_YORK).toInstant(), reset);
        assertEquals(at("2026-03-09T04:00:00Z"), reset);
        assertEquals(QuotaPeriod.DAY.window(noon, NEW_YORK) + 1, QuotaPeriod.DAY.window(reset, NEW_YORK));
        assertEquals(QuotaPeriod.DAY.window(noon, NEW_YORK), QuotaPeriod.DAY.window(reset.minusSeconds(1), NEW_YORK));
    }

    @Test
    void foreverNeverResets() {
        assertEquals(0, QuotaPeriod.FOREVER.window(at("2030-01-01T00:00:00Z"), ISTANBUL));
        assertTrue(QuotaPeriod.FOREVER.resetAt(at("2030-01-01T00:00:00Z"), UTC).isEmpty());
    }

    @Test
    void intervalsAreAlignedToLocalMidnight() {
        QuotaPeriod six = QuotaPeriod.interval(Duration.ofHours(6));
        long morning = six.window(at("2026-03-10T05:59:59Z"), UTC);
        assertEquals(morning + 1, six.window(at("2026-03-10T06:00:00Z"), UTC));
        assertEquals(at("2026-03-10T06:00:00Z"), six.resetAt(at("2026-03-10T05:00:00Z"), UTC).orElseThrow());
        assertEquals(at("2026-03-11T00:00:00Z"), six.resetAt(at("2026-03-10T18:00:00Z"), UTC).orElseThrow());
        // Istanbul is UTC+3, so its 06:00 boundary is 03:00 UTC
        assertEquals(at("2026-03-10T03:00:00Z"), six.resetAt(at("2026-03-10T00:30:00Z"), ISTANBUL).orElseThrow());
        QuotaPeriod minute = QuotaPeriod.interval(Duration.ofMinutes(1));
        assertEquals(at("2026-03-10T10:01:00Z"), minute.resetAt(at("2026-03-10T10:00:30Z"), UTC).orElseThrow());
    }

    @Test
    void aResetIsAlwaysInTheFutureAndMatchesTheNextWindow() {
        List<QuotaPeriod> periods = List.of(QuotaPeriod.DAY, QuotaPeriod.WEEK,
                QuotaPeriod.interval(Duration.ofHours(5)), QuotaPeriod.interval(Duration.ofDays(3)));
        for (ZoneId zone : List.of(UTC, ISTANBUL, NEW_YORK, ZoneId.of("Asia/Kolkata"))) {
            for (QuotaPeriod period : periods) {
                for (Instant now = at("2026-03-07T00:00:00Z"); now.isBefore(at("2026-03-12T00:00:00Z"));
                     now = now.plusSeconds(3571)) {
                    Instant reset = period.resetAt(now, zone).orElseThrow();
                    String where = period + " " + zone + " " + now;
                    assertTrue(reset.isAfter(now), where);
                    assertTrue(period.window(reset, zone) > period.window(now, zone), where);
                    assertEquals(period.window(now, zone), period.window(reset.minusSeconds(1), zone), where);
                }
            }
        }
    }

    @Test
    void durationsParseWithUnitsAndBounds() {
        assertEquals(Duration.ofHours(6), QuotaPeriod.parseDuration("6h").orElseThrow());
        assertEquals(Duration.ofMinutes(90), QuotaPeriod.parseDuration("90m").orElseThrow());
        assertEquals(Duration.ofHours(36), QuotaPeriod.parseDuration("1d12h").orElseThrow());
        assertEquals(Duration.ofDays(7), QuotaPeriod.parseDuration("1w").orElseThrow());
        assertEquals(Duration.ofMinutes(1), QuotaPeriod.parseDuration("60s").orElseThrow());
        for (String bad : List.of("", "6", "h", "30s", "0m", "367d", "-1h", "1.5h", "6 h", "6H", "1h-", "abc", "1x")) {
            assertTrue(QuotaPeriod.parseDuration(bad).isEmpty(), bad);
        }
        assertTrue(QuotaPeriod.parseDuration(null).isEmpty());
        assertEquals(QuotaPeriod.WEEK, QuotaPeriod.named("WEEK").orElseThrow());
        assertTrue(QuotaPeriod.named("month").isEmpty());
    }

    // ---- one counter

    private static QuotaSpec spec(QuotaSpec.Kind kind, int amount, QuotaPeriod period, boolean perPlayer, String entry) {
        return new QuotaSpec(QuotaSpec.keyOf(SHOP, entry, kind), kind, amount, period, perPlayer);
    }

    @Test
    void aCounterBelongsToItsWindow() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, true, "wheat");
        Instant monday = at("2026-03-09T10:00:00Z");
        assertEquals(5, limit.left("", monday, UTC));
        String after = limit.after("", 2, monday, UTC);
        assertEquals(3, limit.left(after, monday, UTC));
        Instant lastSecond = at("2026-03-09T23:59:59Z");
        String more = limit.after(after, 3, lastSecond, UTC);
        assertEquals(0, limit.left(more, lastSecond, UTC));
        assertEquals(5, limit.left(more, at("2026-03-10T00:00:00Z"), UTC), "the next day counts from zero");
        String reset = limit.after(more, 1, at("2026-03-10T00:00:00Z"), UTC);
        assertEquals(1, limit.used(reset, at("2026-03-10T12:00:00Z"), UTC), "the stored count restarts at the new window");
        assertEquals(5, limit.left("garbage", monday, UTC), "malformed text counts as unused");
        assertEquals(5, limit.left(":3", monday, UTC));
        assertEquals(5, limit.left("12:x", monday, UTC));
        assertEquals(5, limit.left(null, monday, UTC));
    }

    @Test
    void aLoweredLimitNeverShowsNegativeLeft() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 2, QuotaPeriod.FOREVER, true, "wheat");
        assertEquals(0, limit.left("0:7", at("2026-03-09T10:00:00Z"), UTC));
    }

    @Test
    void stockRefillsAtTheRestockBoundary() {
        QuotaSpec stock = spec(QuotaSpec.Kind.STOCK, 10, QuotaPeriod.interval(Duration.ofHours(6)), false, "wheat");
        String sold = stock.after("", 10, at("2026-03-10T00:10:00Z"), UTC);
        assertEquals(0, stock.left(sold, at("2026-03-10T05:59:59Z"), UTC));
        assertEquals(10, stock.left(sold, at("2026-03-10T06:00:00Z"), UTC), "back to full at the boundary");
        assertEquals(4, stock.left(stock.after(sold, 6, at("2026-03-10T06:30:00Z"), UTC), at("2026-03-10T07:00:00Z"), UTC));
        QuotaSpec never = spec(QuotaSpec.Kind.STOCK, 10, QuotaPeriod.FOREVER, false, "diamond");
        assertEquals(0, never.left(never.after("", 10, at("2026-03-10T00:00:00Z"), UTC), at("2030-01-01T00:00:00Z"), UTC),
                "stock without restock never refills");
    }

    @Test
    void aSpecNeedsAGeneratedKeyAndAReasonableAmount() {
        Identifier user = new Identifier("vibecore", "mine");
        assertThrows(IllegalArgumentException.class,
                () -> new QuotaSpec(user, QuotaSpec.Kind.STOCK, 1, QuotaPeriod.FOREVER, false));
        assertThrows(IllegalArgumentException.class, () -> spec(QuotaSpec.Kind.STOCK, 0, QuotaPeriod.FOREVER, false, "x"));
        assertThrows(IllegalArgumentException.class,
                () -> spec(QuotaSpec.Kind.STOCK, QuotaSpec.MAX_AMOUNT + 1, QuotaPeriod.FOREVER, false, "x"));
        assertThrows(IllegalArgumentException.class, () -> QuotaPeriod.interval(Duration.ofSeconds(30)));
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 1, QuotaPeriod.DAY, true, "wheat");
        assertEquals("vibecore-generated:shop/farm/wheat/buy", limit.key().toString());
        assertTrue(limit.definition().scope().persistent());
        assertTrue(limit.definition().check(VariableValue.text("99999:999999")).isAccepted());
    }

    // ---- the store

    private static final class TestClock extends Clock {
        private Instant now;

        TestClock(String start) {
            this.now = at(start);
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private record Rig(VariableStore store, ShopQuotas quotas, TestClock clock) {
    }

    private static Rig rig(int maxPerPlayer, QuotaSpec... specs) {
        VariableStore store = VariableStore.create(List.of(), maxPerPlayer).orThrow();
        TestClock clock = new TestClock("2026-03-10T10:00:00Z");
        ShopQuotas quotas = new ShopQuotas(() -> store, clock, () -> UTC);
        List<QuotaSpec> list = List.of(specs);
        assertTrue(store.defineGenerated(list.stream().map(QuotaSpec::definition).toList()).isAccepted());
        quotas.replace(list);
        return new Rig(store, quotas, clock);
    }

    private static List<Action.Emit> claim(Object... pairs) {
        List<Action.Emit> effects = new ArrayList<>();
        for (int index = 0; index < pairs.length; index += 2) {
            effects.add(new Action.Emit("quota", Map.of("key", ((QuotaSpec) pairs[index]).key().toString(),
                    "amount", String.valueOf(pairs[index + 1]))));
        }
        return effects;
    }

    private static final class FakeWorld implements SideEffects {
        final AtomicInteger performed = new AtomicInteger();
        final AtomicInteger undone = new AtomicInteger();
        boolean refuse;

        @Override
        public Result<Undo> perform(List<Action.Emit> effects) {
            if (refuse) {
                return Result.rejected("transaction", UNMET, "not enough money");
            }
            performed.incrementAndGet();
            return Result.accepted(undone::incrementAndGet);
        }
    }

    private static Result<SideEffects.Undo> run(Rig rig, UUID player, FakeWorld world, List<Action.Emit> effects) {
        return rig.quotas().transact(player, effects, world, problem -> problem.code() + ":" + problem.detail(), "failed");
    }

    @Test
    void aPurchaseUsesTheCounterAndRefusesWhenItWouldExceedIt() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 3, QuotaPeriod.DAY, true, "wheat");
        Rig rig = rig(256, limit);
        FakeWorld world = new FakeWorld();
        assertTrue(run(rig, ALEX, world, claim(limit, 2)).isAccepted());
        assertEquals(1, rig.quotas().view(limit.key(), ALEX).orElseThrow().left());
        Result<SideEffects.Undo> refused = run(rig, ALEX, world, claim(limit, 2));
        assertFalse(refused.isAccepted());
        assertEquals("buy-limit:1", refused.problems().getFirst().detail(), "names the kind and what is left");
        assertEquals(1, world.performed.get(), "the refused purchase never reached money or items");
        assertEquals(1, rig.quotas().view(limit.key(), ALEX).orElseThrow().left(), "nothing was used up");
        assertEquals(3, rig.quotas().view(limit.key(), BEA).orElseThrow().left(), "limits are per player");
        assertTrue(run(rig, ALEX, world, claim(limit, 1)).isAccepted(), "the exact rest fits");
        assertEquals(0, rig.quotas().view(limit.key(), ALEX).orElseThrow().left());
    }

    @Test
    void severalAllowancesAreAllOrNothing() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, true, "wheat");
        QuotaSpec stock = spec(QuotaSpec.Kind.STOCK, 3, QuotaPeriod.FOREVER, false, "wheat");
        Rig rig = rig(256, limit, stock);
        FakeWorld world = new FakeWorld();
        Result<SideEffects.Undo> refused = run(rig, ALEX, world, claim(limit, 4, stock, 4));
        assertFalse(refused.isAccepted());
        assertTrue(refused.problems().getFirst().detail().startsWith("stock:3"));
        assertEquals(5, rig.quotas().view(limit.key(), ALEX).orElseThrow().left(), "the limit was not touched either");
        assertEquals(3, rig.quotas().view(stock.key(), ALEX).orElseThrow().left());
        assertEquals(0, world.performed.get());
        assertTrue(run(rig, ALEX, world, claim(limit, 3, stock, 3)).isAccepted());
        assertEquals(2, rig.quotas().view(limit.key(), ALEX).orElseThrow().left());
        assertEquals(0, rig.quotas().view(stock.key(), BEA).orElseThrow().left(), "stock is shared by everyone");
        assertFalse(run(rig, BEA, world, claim(limit, 1, stock, 1)).isAccepted(), "sold out for the other player");
        assertEquals(5, rig.quotas().view(limit.key(), BEA).orElseThrow().left(), "and her limit stays untouched");
    }

    @Test
    void aFailedTransferLeavesTheCountersAlone() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, true, "wheat");
        Rig rig = rig(256, limit);
        FakeWorld world = new FakeWorld();
        world.refuse = true;
        assertFalse(run(rig, ALEX, world, claim(limit, 1)).isAccepted());
        assertEquals(5, rig.quotas().view(limit.key(), ALEX).orElseThrow().left());
        assertFalse(rig.store().serializePersistent().contains("player " + ALEX));
    }

    @Test
    void aCounterThatCannotBeWrittenTakesTheTransferBack() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, true, "wheat");
        // the quota is known to the shop but its hidden variable was never declared, so the write fails
        VariableStore store = VariableStore.create(List.of(), 256).orThrow();
        ShopQuotas quotas = new ShopQuotas(() -> store, new TestClock("2026-03-10T10:00:00Z"), () -> UTC);
        quotas.replace(List.of(limit));
        FakeWorld world = new FakeWorld();
        Result<SideEffects.Undo> result = quotas.transact(ALEX, claim(limit, 1), world, problem -> "refused", "failed");
        assertFalse(result.isAccepted());
        assertEquals("failed", result.problems().getFirst().detail());
        assertEquals(1, world.performed.get());
        assertEquals(1, world.undone.get(), "the money and items were given back");
    }

    @Test
    void undoingACommittedPurchaseRestoresTheCountersAndTheTransfer() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, true, "wheat");
        Rig rig = rig(256, limit);
        FakeWorld world = new FakeWorld();
        SideEffects.Undo undo = run(rig, ALEX, world, claim(limit, 2)).orThrow();
        assertEquals(3, rig.quotas().view(limit.key(), ALEX).orElseThrow().left());
        undo.undo();
        assertEquals(5, rig.quotas().view(limit.key(), ALEX).orElseThrow().left());
        assertEquals(1, world.undone.get());
        assertFalse(rig.store().serializePersistent().contains(limit.key().toString()),
                "an undone first use leaves no value behind");
    }

    @Test
    void periodsAndRestockFollowTheClock() {
        QuotaSpec daily = spec(QuotaSpec.Kind.BUY_LIMIT, 1, QuotaPeriod.DAY, true, "wheat");
        QuotaSpec restock = spec(QuotaSpec.Kind.STOCK, 2, QuotaPeriod.interval(Duration.ofHours(6)), false, "wheat");
        Rig rig = rig(256, daily, restock);
        FakeWorld world = new FakeWorld();
        assertTrue(run(rig, ALEX, world, claim(daily, 1, restock, 2)).isAccepted());
        assertFalse(run(rig, ALEX, world, claim(daily, 1)).isAccepted());
        ShopQuotas.View view = rig.quotas().view(restock.key(), ALEX).orElseThrow();
        assertEquals(0, view.left());
        assertEquals(at("2026-03-10T12:00:00Z"), view.resetAt());
        rig.clock().advance(Duration.ofHours(2));
        assertEquals(2, rig.quotas().view(restock.key(), BEA).orElseThrow().left(), "stock refilled at 12:00");
        assertEquals(0, rig.quotas().view(daily.key(), ALEX).orElseThrow().left());
        assertEquals(at("2026-03-11T00:00:00Z"), rig.quotas().view(daily.key(), ALEX).orElseThrow().resetAt());
        rig.clock().advance(Duration.ofHours(12));
        assertEquals(1, rig.quotas().view(daily.key(), ALEX).orElseThrow().left(), "the next day");
        assertNull(rig.quotas().view(daily.key(), BEA).orElseThrow().resetAt(), "an untouched counter has no reset to show");
    }

    @Test
    void theTimeZoneDecidesWhereTheDayEnds() {
        QuotaSpec daily = spec(QuotaSpec.Kind.BUY_LIMIT, 1, QuotaPeriod.DAY, true, "wheat");
        VariableStore store = VariableStore.create(List.of(), 256).orThrow();
        store.defineGenerated(List.of(daily.definition()));
        TestClock clock = new TestClock("2026-03-10T20:00:00Z");
        ZoneId[] zone = {UTC};
        ShopQuotas quotas = new ShopQuotas(() -> store, clock, () -> zone[0]);
        quotas.replace(List.of(daily));
        assertTrue(quotas.transact(ALEX, claim(daily, 1), new FakeWorld(), p -> "x", "f").isAccepted());
        clock.advance(Duration.ofHours(2));
        assertEquals(0, quotas.view(daily.key(), ALEX).orElseThrow().left(), "22:00 UTC is still the same UTC day");
        zone[0] = ISTANBUL;
        assertEquals(1, quotas.view(daily.key(), ALEX).orElseThrow().left(), "01:00 in Istanbul is the next day");
    }

    @Test
    void serverLimitsAreSharedAndPlayerLimitsAreNot() {
        QuotaSpec shared = spec(QuotaSpec.Kind.BUY_LIMIT, 2, QuotaPeriod.DAY, false, "wheat");
        QuotaSpec own = spec(QuotaSpec.Kind.BUY_LIMIT, 2, QuotaPeriod.DAY, true, "carrot");
        Rig rig = rig(256, shared, own);
        FakeWorld world = new FakeWorld();
        assertTrue(run(rig, ALEX, world, claim(shared, 2, own, 2)).isAccepted());
        assertFalse(run(rig, BEA, world, claim(shared, 1)).isAccepted());
        assertTrue(run(rig, BEA, world, claim(own, 2)).isAccepted());
        assertEquals(0, rig.quotas().view(shared.key(), BEA).orElseThrow().left());
    }

    @Test
    void unknownAllowancesAreRefusedAndEmptyClaimsPass() {
        Rig rig = rig(256);
        QuotaSpec ghost = spec(QuotaSpec.Kind.STOCK, 1, QuotaPeriod.FOREVER, false, "ghost");
        assertFalse(run(rig, ALEX, new FakeWorld(), claim(ghost, 1)).isAccepted());
        assertTrue(run(rig, ALEX, new FakeWorld(), List.of()).isAccepted());
        assertFalse(rig.quotas().allows(ghost.key(), ALEX, 1));
        assertTrue(rig.quotas().view(ghost.key(), ALEX).isEmpty());
        assertEquals("", rig.quotas().text("left:ghost", ALEX, key -> null));
    }

    // ---- hidden variables: reloads and clashes

    @Test
    void countersSurviveRestartsReloadsAndRemovedLimits() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, true, "wheat");
        Rig first = rig(256, limit);
        assertTrue(run(first, ALEX, new FakeWorld(), claim(limit, 2)).isAccepted());
        String saved = first.store().serializePersistent();

        // a restart: the stored text is loaded before the shops declare their counters
        VariableStore second = VariableStore.create(List.of(), 256).orThrow();
        assertTrue(second.loadPersistent(saved).isAccepted());
        assertEquals(1, second.orphanCount(), "until declared the value is kept as an orphan");
        assertEquals(1, second.defineGenerated(List.of(limit.definition())).orThrow());
        assertEquals(0, second.orphanCount());
        ShopQuotas quotas = new ShopQuotas(() -> second, new TestClock("2026-03-10T10:00:00Z"), () -> UTC);
        quotas.replace(List.of(limit));
        assertEquals(3, quotas.view(limit.key(), ALEX).orElseThrow().left());

        // the limit is removed from the shop file and the shops reload: the number is kept, not lost
        assertTrue(second.defineGenerated(List.of()).isAccepted());
        assertEquals(1, second.orphanCount());
        assertTrue(second.serializePersistent().contains(limit.key().toString()));
        // and added back
        assertEquals(1, second.defineGenerated(List.of(limit.definition())).orThrow());
        assertEquals(3, quotas.view(limit.key(), ALEX).orElseThrow().left());

        // a changed scope releases the value instead of misreading it
        QuotaSpec shared = new QuotaSpec(limit.key(), QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, false);
        assertTrue(second.defineGenerated(List.of(shared.definition())).isAccepted());
        assertEquals(1, second.orphanCount(), "a per-player value does not fit a server-wide counter");
    }

    private static VariableDefinition number(Identifier key) {
        return new VariableDefinition(key, VariableType.NUMBER, VariableScope.PERSISTENT_PLAYER,
                VariableValue.number(0), 0, 10, 0);
    }

    @Test
    void generatedAndUserVariablesCannotClash() {
        VariableDefinition clash = number(new Identifier(VariableStore.GENERATED_NAMESPACE, "mine"));
        assertFalse(VariableStore.create(List.of(clash), 8).isAccepted(), "user declarations cannot use the namespace");
        Result<VariableDefinition> read = VariableDefinition.read(Map.of("key", VariableStore.GENERATED_NAMESPACE + ":mine",
                "type", "number", "scope", "persistent-player"));
        assertFalse(read.isAccepted());
        assertEquals("reserved", read.problems().getFirst().code());
        VariableStore store = VariableStore.create(List.of(), 8).orThrow();
        assertFalse(store.defineGenerated(List.of(number(new Identifier("vibecore", "coins")))).isAccepted(),
                "only the reserved namespace may be generated");
        QuotaSpec a = spec(QuotaSpec.Kind.STOCK, 1, QuotaPeriod.FOREVER, false, "a");
        assertFalse(store.defineGenerated(List.of(a.definition(), a.definition())).isAccepted(), "no duplicates");
    }

    @Test
    void hiddenCountersDoNotUseUpThePerPlayerValueLimit() {
        List<QuotaSpec> specs = new ArrayList<>();
        for (int index = 0; index < 6; index++) {
            specs.add(spec(QuotaSpec.Kind.BUY_LIMIT, 5, QuotaPeriod.DAY, true, "item" + index));
        }
        Rig rig = rig(2, specs.toArray(QuotaSpec[]::new));
        for (QuotaSpec spec : specs) {
            assertTrue(run(rig, ALEX, new FakeWorld(), claim(spec, 1)).isAccepted(), spec.key().toString());
        }
        VariableDefinition mine = number(new Identifier("vibecore", "mine"));
        VariableDefinition other = number(new Identifier("vibecore", "other"));
        VariableStore store = VariableStore.create(List.of(mine, other), 2).orThrow();
        store.defineGenerated(specs.stream().map(QuotaSpec::definition).toList());
        for (QuotaSpec spec : specs) {
            assertTrue(store.set(spec.key(), VariableContext.player(ALEX), VariableValue.text("0:1")).isAccepted());
        }
        assertTrue(store.set(mine.key(), VariableContext.player(ALEX), VariableValue.number(1)).isAccepted());
        assertTrue(store.set(other.key(), VariableContext.player(ALEX), VariableValue.number(1)).isAccepted(),
                "the user's own values still have all of their room");
    }

    @Test
    void claimsAreSummedPerKeyAndTextsAreFormatted() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 9, QuotaPeriod.DAY, true, "wheat");
        List<ShopQuotas.Claim> claims = ShopQuotas.claims(claim(limit, 2, limit, 3));
        assertEquals(List.of(new ShopQuotas.Claim(limit.key(), 5)), claims);
        assertEquals("20s", ShopQuotas.format(20));
        assertEquals("7m 30s", ShopQuotas.format(450));
        assertEquals("5h 12m", ShopQuotas.format(5 * 3600 + 12 * 60 + 59));
        assertEquals("2d 3h", ShopQuotas.format(2 * 86400 + 3 * 3600 + 59));
        Rig rig = rig(256, limit);
        assertTrue(run(rig, ALEX, new FakeWorld(), claim(limit, 4)).isAccepted());
        assertEquals("5", rig.quotas().text("left:farm/wheat/buy", ALEX, key -> null));
        assertEquals("9", rig.quotas().text("max:farm/wheat/buy", ALEX, key -> null));
        assertEquals(" resets in 14h 0m", rig.quotas().text("reset:farm/wheat/buy", ALEX,
                key -> key.equals("shop.quota.reset") ? " resets in {0}" : null));
        assertEquals("", rig.quotas().text("reset:farm/wheat/buy", BEA, key -> " x {0}"),
                "a player who has used nothing sees no reset");
        assertEquals("", rig.quotas().text("nonsense", ALEX, key -> null));
    }

    @Test
    void theQuotaFactAsksTheStoreAndPassesOtherFactsOn() {
        QuotaSpec limit = spec(QuotaSpec.Kind.BUY_LIMIT, 3, QuotaPeriod.DAY, true, "wheat");
        Rig rig = rig(256, limit);
        Facts next = fact -> Result.accepted(fact.type().equals("permission"));
        Facts facts = rig.quotas().facts(ALEX, next);
        Condition.Fact one = new Condition.Fact("quota", Map.of("key", limit.key().toString(), "amount", "1"));
        Condition.Fact four = new Condition.Fact("quota", Map.of("key", limit.key().toString(), "amount", "4"));
        assertTrue(facts.test(one).orThrow());
        assertFalse(facts.test(four).orThrow(), "more than is left");
        assertTrue(facts.test(new Condition.Fact("permission", Map.of("node", "x"))).orThrow());
        assertFalse(facts.test(new Condition.Fact("money", Map.of("amount", "1"))).orThrow());
    }
}
