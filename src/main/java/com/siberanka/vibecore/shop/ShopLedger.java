package com.siberanka.vibecore.shop;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Completed shop transactions, one line each, appended to {@code data/transactions.log} next to the
 * compensation records of failed reverts. The file is rotated to {@code transactions.log.1} when it passes
 * {@link #ROTATE_BYTES}; reading looks only at the newest {@link #TAIL_BYTES}.
 *
 * <pre>
 * 2026-12-05T10:15:30Z shop-trade player=&lt;uuid&gt; name=Steve shop=farm entry=wheat kind=buy material=wheat amount=16 price=24
 * </pre>
 */
public final class ShopLedger {

    public static final String TAG = "shop-trade";
    public static final long ROTATE_BYTES = 8L * 1024 * 1024;
    public static final int TAIL_BYTES = 512 * 1024;
    public static final int MAX_LIMIT = 50;

    /** One completed transaction; {@code kind} is buy, sell or sell-all. */
    public record Trade(Instant time, UUID player, String name, String shop, String entry, String kind,
                        String material, long amount, BigDecimal price, String currency) {
        public Trade(Instant time, UUID player, String name, String shop, String entry, String kind,
                     String material, long amount, BigDecimal price) {
            this(time, player, name, shop, entry, kind, material, amount, price, ShopCurrency.DEFAULT_ID);
        }
    }

    private final Path file;
    private final Logger logger;

    public ShopLedger(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    /** Appends a line; a failure is logged and never undoes the purchase it records. */
    public synchronized void append(Trade trade) {
        try {
            Files.createDirectories(file.getParent());
            if (Files.exists(file) && Files.size(file) > ROTATE_BYTES) {
                Files.move(file, file.resolveSibling(file.getFileName() + ".1"), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(file, format(trade) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException failure) {
            logger.log(Level.SEVERE, "Could not record the shop transaction: " + format(trade), failure);
        }
    }

    static String clean(String text) {
        return text.replaceAll("[^A-Za-z0-9_.-]", "_");
    }

    public static String format(Trade trade) {
        return trade.time() + " " + TAG + " player=" + trade.player() + " name=" + clean(trade.name())
                + " shop=" + clean(trade.shop()) + " entry=" + clean(trade.entry()) + " kind=" + trade.kind()
                + " material=" + clean(trade.material()) + " amount=" + trade.amount()
                + " price=" + trade.price().stripTrailingZeros().toPlainString()
                + " currency=" + clean(trade.currency());
    }

    public static Optional<Trade> parse(String line) {
        String[] parts = line.trim().split(" ");
        if (parts.length < 3 || !parts[1].equals(TAG)) {
            return Optional.empty();
        }
        Map<String, String> values = new HashMap<>();
        for (int index = 2; index < parts.length; index++) {
            int equals = parts[index].indexOf('=');
            if (equals > 0) {
                values.put(parts[index].substring(0, equals), parts[index].substring(equals + 1));
            }
        }
        try {
            return Optional.of(new Trade(Instant.parse(parts[0]), UUID.fromString(values.get("player")),
                    values.get("name"), values.get("shop"), values.get("entry"), values.get("kind"),
                    values.get("material"), Long.parseLong(values.get("amount")), new BigDecimal(values.get("price")),
                    values.getOrDefault("currency", ShopCurrency.DEFAULT_ID)));
        } catch (RuntimeException malformed) {
            return Optional.empty();
        }
    }

    /**
     * The newest transactions, newest first.
     *
     * @param name  only this player's (case-insensitive), or null for everyone
     * @param limit how many, 1 to {@link #MAX_LIMIT}
     */
    public synchronized List<Trade> recent(String name, int limit) {
        int bounded = Math.max(1, Math.min(limit, MAX_LIMIT));
        List<Trade> found = new ArrayList<>();
        for (String line : tail().reversed()) {
            Optional<Trade> trade = parse(line);
            if (trade.isPresent() && (name == null || trade.get().name().equalsIgnoreCase(clean(name)))) {
                found.add(trade.get());
                if (found.size() == bounded) {
                    break;
                }
            }
        }
        return found;
    }

    private List<String> tail() {
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try (RandomAccessFile reader = new RandomAccessFile(file.toFile(), "r")) {
            long length = reader.length();
            long start = Math.max(0, length - TAIL_BYTES);
            reader.seek(start);
            byte[] bytes = new byte[(int) (length - start)];
            reader.readFully(bytes);
            List<String> lines = new ArrayList<>(List.of(new String(bytes, StandardCharsets.UTF_8)
                    .split("\n", -1)));
            if (start > 0 && !lines.isEmpty()) {
                lines.removeFirst();
            }
            return lines;
        } catch (IOException failure) {
            logger.log(Level.WARNING, "Could not read the shop transaction log", failure);
            return List.of();
        }
    }
}
