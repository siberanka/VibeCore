package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableScope;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;

/**
 * One counted allowance of a shop entry: bundles a player may buy (or sell) per period, or bundles the shop
 * has in stock. It is stored in one hidden persistent text variable {@code "<window>:<used>"} so the window
 * and the count always change together. A counter whose window is not the current one counts as zero.
 *
 * @param key       the generated variable, {@code vibecore-generated:<shop>/<entry>/<buy|sell|stock>}
 * @param kind      what the allowance is
 * @param amount    bundles per window
 * @param period    when the counter starts again
 * @param perPlayer true for one counter per player, false for one counter for the whole server
 */
public record QuotaSpec(Identifier key, Kind kind, int amount, QuotaPeriod period, boolean perPlayer) {

    public enum Kind { BUY_LIMIT, SELL_LIMIT, STOCK }

    /** Largest amount of a limit or stock. */
    public static final int MAX_AMOUNT = 1_000_000;
    private static final int STORED_LENGTH = 40;

    public QuotaSpec {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(period, "period");
        if (!VariableStore.isGenerated(key) || amount < 1 || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("invalid quota");
        }
    }

    /** The hidden variable that stores the counter. */
    public VariableDefinition definition() {
        return new VariableDefinition(key, com.siberanka.vibecore.variable.VariableType.TEXT,
                perPlayer ? VariableScope.PERSISTENT_PLAYER : VariableScope.PERSISTENT_GLOBAL,
                VariableValue.text(""), -VariableDefinition.NUMBER_LIMIT, VariableDefinition.NUMBER_LIMIT,
                STORED_LENGTH);
    }

    /** Bundles already used in the window that contains {@code now}; malformed text counts as unused. */
    public long used(String stored, Instant now, ZoneId zone) {
        int colon = stored == null ? -1 : stored.indexOf(':');
        if (colon < 1) {
            return 0;
        }
        try {
            long window = Long.parseLong(stored.substring(0, colon));
            long used = Long.parseLong(stored.substring(colon + 1));
            return window == period.window(now, zone) && used > 0 ? used : 0;
        } catch (NumberFormatException malformed) {
            return 0;
        }
    }

    public long left(String stored, Instant now, ZoneId zone) {
        return Math.max(0, amount - used(stored, now, zone));
    }

    /** The stored text after {@code add} more bundles are used in the current window. */
    public String after(String stored, long add, Instant now, ZoneId zone) {
        return period.window(now, zone) + ":" + (used(stored, now, zone) + add);
    }

    public Optional<Instant> resetAt(Instant now, ZoneId zone) {
        return period.resetAt(now, zone);
    }

    /** Key of the generated variable of an entry's allowance. */
    public static Identifier keyOf(Identifier shop, String entry, Kind kind) {
        return new Identifier(VariableStore.GENERATED_NAMESPACE, "shop/" + shop.path() + "/" + entry + "/"
                + switch (kind) {
                    case BUY_LIMIT -> "buy";
                    case SELL_LIMIT -> "sell";
                    case STOCK -> "stock";
                });
    }

    /** Whether a key is within the identifier length limit. */
    public static boolean keyFits(Identifier shop, String entry) {
        return Identifier.isValidPath("shop/" + shop.path() + "/" + entry + "/stock");
    }
}
