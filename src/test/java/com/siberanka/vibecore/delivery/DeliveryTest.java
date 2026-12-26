package com.siberanka.vibecore.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.delivery.DeliveryBook.Answer;
import com.siberanka.vibecore.delivery.DeliveryRecord.State;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DeliveryTest {

    private static final List<Reward> REWARDS = List.of(new Reward("item", "diamond", null, 1, false));

    private static DeliveryBook open(Path folder) throws IOException {
        return DeliveryBook.open(folder.resolve("data/deliveries.jsonl"), () -> 1000);
    }

    @Test
    void aTransactionIsAcceptedOncePerPackageAcrossRestarts(@TempDir Path folder) throws IOException {
        DeliveryBook book = open(folder);
        assertEquals(Answer.QUEUED, book.request("tx-1", "vip", "Steve", null, REWARDS));
        assertEquals(Answer.DUPLICATE, book.request("tx-1", "vip", "steve", null, REWARDS));
        assertEquals(Answer.QUEUED, book.request("tx-1", "crate", "Steve", null, REWARDS));
        assertEquals(Answer.PLAYER_MISMATCH, book.request("tx-1", "vip", "Alex", null, REWARDS));
        assertEquals(Answer.PLAYER_MISMATCH, book.request("tx-1", "other", "Alex", null, REWARDS));
        DeliveryBook again = open(folder);
        assertEquals(Answer.DUPLICATE, again.request("tx-1", "vip", "Steve", null, REWARDS));
        assertEquals(2, again.waiting().size());
        assertEquals(REWARDS, again.find("tx-1", "vip").orElseThrow().rewards());
    }

    @Test
    void anInterruptedDeliveryIsNeverGivenAgain(@TempDir Path folder) throws IOException {
        DeliveryBook book = open(folder);
        book.request("tx-1", "vip", "Steve", null, REWARDS);
        book.write(book.find("tx-1", "vip").orElseThrow().with(State.DELIVERING, List.of(), "", 1));
        DeliveryBook again = open(folder);
        assertEquals(State.INTERRUPTED, again.find("tx-1", "vip").orElseThrow().state());
        assertTrue(again.waiting().isEmpty());
        assertEquals(Answer.DUPLICATE, again.request("tx-1", "vip", "Steve", null, REWARDS));
    }

    @Test
    void refundsCancelWhatWaitsAndRefuseWhatComesLater(@TempDir Path folder) throws IOException {
        DeliveryBook book = open(folder);
        book.request("tx-1", "vip", "Steve", UUID.randomUUID(), REWARDS);
        assertEquals(State.CANCELLED, book.refund("tx-1").getFirst().state());
        assertEquals(Answer.REFUNDED_BEFORE, book.request("tx-1", "crate", "Steve", null, REWARDS));
        book.refund("tx-2");
        assertEquals(Answer.REFUNDED_BEFORE, open(folder).request("tx-2", "vip", "Steve", null, REWARDS));

        Reward permission = new Reward("permission", "x.vip", null, 0, true);
        book.request("tx-3", "vip", "Steve", null, List.of(permission));
        book.write(book.find("tx-3", "vip").orElseThrow().with(State.DELIVERED, List.of(permission), "", 1));
        assertEquals(State.REFUND_QUEUED, book.refund("tx-3").getFirst().state());
        assertTrue(book.refund("tx-3").isEmpty(), "a second refund changes nothing");
        assertEquals(List.of(permission), open(folder).find("tx-3", "vip").orElseThrow().applied());
        assertTrue(book.recent(10).stream().noneMatch(record -> record.pkg().equals("*")));
    }

    @Test
    void aHalfWrittenLineIsDroppedButOtherDamageStops(@TempDir Path folder) throws IOException {
        DeliveryBook book = open(folder);
        book.request("tx-1", "vip", "Steve", null, REWARDS);
        Path file = folder.resolve("data/deliveries.jsonl");
        Files.writeString(file, "{\"tx\":\"tx-2\",\"pk", StandardOpenOption.APPEND);
        DeliveryBook again = open(folder);
        assertEquals(1, again.waiting().size());
        assertEquals(Answer.QUEUED, again.request("tx-2", "vip", "Steve", null, REWARDS));
        assertEquals(2, open(folder).waiting().size());
        Files.writeString(file, "garbage\n", StandardOpenOption.APPEND);
        assertThrows(IOException.class, () -> open(folder));
    }

    @Test
    void identifiersFromTheStoreAreRestricted() {
        for (String good : List.of("tbx-1234a5678-abc", "A1:b.c_d")) {
            assertTrue(DeliveryBook.TX.matcher(good).matches(), good);
        }
        for (String bad : List.of("", "a b", "../x", "a\n", "{transaction}", "x".repeat(129))) {
            assertTrue(!DeliveryBook.TX.matcher(bad).matches(), bad);
        }
        for (String bad : List.of("a b", "@a", "*", "{username}", "a;op b")) {
            assertTrue(!DeliveryBook.PLAYER.matcher(bad).matches(), bad);
        }
        assertEquals("vibecore.badge.owned.vibecore.vip", DeliveryService.badgeNode("vibecore:vip"));
    }

    private static com.siberanka.vibecore.core.validation.Result<DeliveryConfig> config(String yaml) {
        return DeliveryConfig.parse(CoreStateLoader.parseYaml(yaml, "stores.yml", new ArrayList<>()),
                material -> material.equals("diamond"));
    }

    @Test
    void packagesAreValidated() throws IOException {
        var loaded = config("""
                schema-version: 1
                packages:
                  vip:
                    rewards:
                      - {permission: x.vip, reversible: true}
                      - {badge: vip}
                      - {variable: example/clicks, add: 5, reversible: true}
                      - {variable: example/sound, set: false}
                      - {item: diamond, amount: 3}
                      - {message: "<green>Thanks"}
                      - {sound: entity.player.levelup}
                      - {open: example}
                """);
        assertTrue(loaded.isAccepted(), () -> loaded.problems().toString());
        List<Reward> rewards = loaded.orThrow().packages().get("vip");
        assertEquals(8, rewards.size());
        assertEquals("vibecore:vip", rewards.get(1).target());
        assertEquals("variable-set", rewards.get(3).type());
        for (String bad : List.of("{item: nothing}", "{item: diamond, amount: 0}", "{permission: 'a b'}",
                "{variable: x}", "{variable: x, add: 1, set: 2}", "{command: op}", "{item: diamond, badge: vip}",
                "{message: ''}", "{permission: a, reversible: sometimes}")) {
            assertTrue(!config("schema-version: 1\npackages: {p: {rewards: [" + bad + "]}}").isAccepted(), bad);
        }
        String shipped = Files.readString(Path.of("src/main/resources/stores.yml"), StandardCharsets.UTF_8);
        assertTrue(config(shipped).isAccepted());
        assertTrue(config(shipped).orThrow().packages().isEmpty());
    }
}
