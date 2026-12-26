package com.siberanka.vibecore.delivery;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.siberanka.vibecore.delivery.DeliveryRecord.State;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * The durable journal of deliveries, {@code data/deliveries.jsonl}: one JSON line per state change, flushed to
 * disk before the call returns. A line is only valid with its line end, so a write cut short by a crash is
 * dropped as a whole. Any other damage stops the book from opening, because forgetting a transaction could give
 * it twice.
 */
public final class DeliveryBook {

    public static final Pattern TX = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}");
    public static final Pattern PLAYER = Pattern.compile(
            "\\.?[A-Za-z0-9_]{1,32}|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    /** Package of the marker that a whole transaction was refunded before anything was asked for. */
    private static final String ANY = "*";
    private static final Gson GSON = new Gson();

    /** What a request did. */
    public enum Answer {
        QUEUED, DUPLICATE, REFUNDED_BEFORE, PLAYER_MISMATCH
    }

    private final Path file;
    private final LongSupplier clock;
    private final Map<String, DeliveryRecord> records = new LinkedHashMap<>();

    private DeliveryBook(Path file, LongSupplier clock) {
        this.file = file;
        this.clock = clock;
    }

    public static DeliveryBook open(Path file, LongSupplier clock) throws IOException {
        DeliveryBook book = new DeliveryBook(file, clock);
        book.load();
        return book;
    }

    private void load() throws IOException {
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        byte[] bytes = Files.readAllBytes(file);
        int end = bytes.length;
        while (end > 0 && bytes[end - 1] != '\n') {
            end--;
        }
        if (end < bytes.length) {
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
                channel.truncate(end);
                channel.force(true);
            }
        }
        int line = 0;
        for (String text : new String(bytes, 0, end, StandardCharsets.UTF_8).split("\n")) {
            line++;
            if (text.isBlank()) {
                continue;
            }
            DeliveryRecord record;
            try {
                record = GSON.fromJson(text, DeliveryRecord.class);
            } catch (JsonParseException | IllegalArgumentException | NullPointerException damaged) {
                throw new IOException("Line " + line + " of " + file.getFileName() + " is damaged");
            }
            if (record == null || record.tx() == null || record.pkg() == null || record.state() == null
                    || record.player() == null) {
                throw new IOException("Line " + line + " of " + file.getFileName() + " is damaged");
            }
            records.remove(key(record.tx(), record.pkg()));
            records.put(key(record.tx(), record.pkg()), record);
        }
        for (DeliveryRecord record : List.copyOf(records.values())) {
            if (record.state() == State.DELIVERING) {
                write(record.with(State.INTERRUPTED, record.applied(), "server stopped while giving", clock.getAsLong()));
            }
        }
    }

    private static String key(String tx, String pkg) {
        return tx + " " + pkg;
    }

    /** Appends a state change; nothing changes in memory unless it reached the disk. */
    public void write(DeliveryRecord record) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        ByteBuffer line = ByteBuffer.wrap((GSON.toJson(record) + "\n").getBytes(StandardCharsets.UTF_8));
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND)) {
            long before = channel.size();
            try {
                while (line.hasRemaining()) {
                    channel.write(line);
                }
                channel.force(true);
            } catch (IOException failure) {
                channel.truncate(before);
                throw failure;
            }
        }
        records.remove(key(record.tx(), record.pkg()));
        records.put(key(record.tx(), record.pkg()), record);
    }

    /** Records a new purchase as queued, once per transaction and package. */
    public Answer request(String tx, String pkg, String player, UUID uuid, List<Reward> rewards) throws IOException {
        if (records.containsKey(key(tx, ANY))) {
            return Answer.REFUNDED_BEFORE;
        }
        DeliveryRecord known = records.get(key(tx, pkg));
        boolean otherPlayer = of(tx).stream().anyMatch(record -> !record.player().equalsIgnoreCase(player));
        if (known != null) {
            return otherPlayer ? Answer.PLAYER_MISMATCH : Answer.DUPLICATE;
        }
        if (otherPlayer) {
            return Answer.PLAYER_MISMATCH;
        }
        write(new DeliveryRecord(tx, pkg, State.QUEUED, player, uuid, clock.getAsLong(), rewards, List.of(), ""));
        return Answer.QUEUED;
    }

    /**
     * Cancels what still waits and asks for what was given to be taken back. A transaction nothing is known of
     * is marked, so a delivery arriving later is refused.
     *
     * @return the changed records
     */
    public List<DeliveryRecord> refund(String tx) throws IOException {
        List<DeliveryRecord> mine = of(tx);
        if (mine.isEmpty()) {
            if (!records.containsKey(key(tx, ANY))) {
                write(new DeliveryRecord(tx, ANY, State.REFUNDED, "", null, clock.getAsLong(), List.of(), List.of(),
                        "refunded before any delivery"));
                return List.of(records.get(key(tx, ANY)));
            }
            return List.of();
        }
        List<DeliveryRecord> changed = new ArrayList<>();
        for (DeliveryRecord record : mine) {
            State next = switch (record.state()) {
                case QUEUED -> State.CANCELLED;
                case DELIVERED, INTERRUPTED -> record.applied().isEmpty() ? State.REFUNDED : State.REFUND_QUEUED;
                default -> null;
            };
            if (next != null) {
                DeliveryRecord updated = record.with(next, record.applied(), "", clock.getAsLong());
                write(updated);
                changed.add(updated);
            }
        }
        // later packages of the same transaction are refused too
        if (!records.containsKey(key(tx, ANY))) {
            write(new DeliveryRecord(tx, ANY, State.REFUNDED, "", null, clock.getAsLong(), List.of(), List.of(), ""));
        }
        return changed;
    }

    public List<DeliveryRecord> of(String tx) {
        return records.values().stream().filter(record -> record.tx().equals(tx) && !record.pkg().equals(ANY))
                .toList();
    }

    public Optional<DeliveryRecord> find(String tx, String pkg) {
        return Optional.ofNullable(records.get(key(tx, pkg)));
    }

    /** Records that wait for their player: deliveries and refunds. */
    public List<DeliveryRecord> waiting() {
        return records.values().stream()
                .filter(record -> record.state() == State.QUEUED || record.state() == State.REFUND_QUEUED).toList();
    }

    /** The latest records, newest first. */
    public List<DeliveryRecord> recent(int limit) {
        List<DeliveryRecord> all = records.values().stream().filter(record -> !record.pkg().equals(ANY)).toList();
        return all.subList(Math.max(0, all.size() - limit), all.size()).reversed();
    }
}
