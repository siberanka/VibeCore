package com.siberanka.vibecore.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShopLedgerTest {

    private static final UUID ALEX = UUID.randomUUID();
    private static final UUID BEA = UUID.randomUUID();

    private static ShopLedger.Trade trade(UUID player, String name, String kind, int minute, String price) {
        return new ShopLedger.Trade(Instant.parse("2026-03-10T10:00:00Z").plusSeconds(minute * 60L), player, name,
                "farm", "wheat", kind, "wheat", 16, new BigDecimal(price));
    }

    @Test
    void aLineRoundTripsAndNamesAreCleaned() {
        ShopLedger.Trade trade = trade(ALEX, "Al ex\n", "buy", 0, "24.50");
        String line = ShopLedger.format(trade);
        assertEquals(1, line.split("\n").length, "one line per transaction");
        ShopLedger.Trade parsed = ShopLedger.parse(line).orElseThrow();
        assertEquals("Al_ex_", parsed.name());
        assertEquals(new BigDecimal("24.5"), parsed.price());
        assertEquals(16, parsed.amount());
        assertEquals(trade.time(), parsed.time());
        assertTrue(ShopLedger.parse("2026-03-10T10:00:00Z compensation-required tx=1 player=x").isEmpty(),
                "other records of the same file are skipped");
        assertTrue(ShopLedger.parse("garbage").isEmpty());
        assertTrue(ShopLedger.parse("2026-03-10T10:00:00Z shop-trade player=not-a-uuid").isEmpty());
    }

    @Test
    void recentShowsTheNewestFirstFiltersByPlayerAndBoundsTheLimit(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("data/transactions.log");
        ShopLedger ledger = new ShopLedger(file, Logger.getAnonymousLogger());
        assertTrue(ledger.recent(null, 10).isEmpty(), "no file yet");
        ledger.append(trade(ALEX, "Alex", "buy", 0, "24"));
        Files.writeString(file, "2026-03-10T10:00:30Z compensation-required tx=ab12 player=" + ALEX + " step=\"x\"\n",
                StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
        ledger.append(trade(BEA, "Bea", "sell", 1, "8"));
        ledger.append(trade(ALEX, "Alex", "sell-all", 2, "40"));
        List<ShopLedger.Trade> all = ledger.recent(null, 10);
        assertEquals(List.of("sell-all", "sell", "buy"), all.stream().map(ShopLedger.Trade::kind).toList());
        assertEquals(List.of("sell-all", "buy"), ledger.recent("alex", 10).stream().map(ShopLedger.Trade::kind).toList());
        assertEquals(1, ledger.recent(null, 1).size());
        assertEquals(3, ledger.recent(null, 9999).size(), "the limit is bounded");
        assertEquals(1, ledger.recent(null, -5).size(), "and at least one");
        assertTrue(ledger.recent("Nobody", 10).isEmpty());
    }

    @Test
    void onlyTheTailIsReadAndALargeFileRotates(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("transactions.log");
        ShopLedger ledger = new ShopLedger(file, Logger.getAnonymousLogger());
        StringBuilder filler = new StringBuilder();
        String old = ShopLedger.format(trade(ALEX, "Old", "buy", 0, "1"));
        for (int index = 0; index < ShopLedger.TAIL_BYTES / old.length() + 50; index++) {
            filler.append(old).append('\n');
        }
        Files.writeString(file, filler.toString(), StandardCharsets.UTF_8);
        ledger.append(trade(BEA, "New", "buy", 5, "2"));
        List<ShopLedger.Trade> recent = ledger.recent(null, 50);
        assertEquals("New", recent.getFirst().name());
        assertEquals(50, recent.size());
        assertTrue(recent.stream().skip(1).allMatch(entry -> entry.name().equals("Old")),
                "a line cut by the start of the tail is dropped, not misread");

        Files.write(file, new byte[(int) ShopLedger.ROTATE_BYTES + 1]);
        ledger.append(trade(BEA, "Fresh", "buy", 6, "3"));
        assertTrue(Files.exists(folder.resolve("transactions.log.1")), "the big file moved aside");
        assertEquals(1, Files.readAllLines(file).size());
        assertFalse(ledger.recent("Fresh", 5).isEmpty());
    }
}
