package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.logic.SideEffects;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Limits and stock of shop entries on top of the variable store.
 *
 * <p>Every allowance is a {@link QuotaSpec} backed by one hidden persistent variable. A purchase is checked
 * against all of its allowances first and the counters are written with {@link VariableStore#applyAll}, one
 * write set, only after the money and items moved, so a refused or failed purchase never uses up anything and a
 * counter write that fails takes the transaction back. All of it runs on the server thread, so no other
 * purchase can slip in between the check and the write.
 */
public final class ShopQuotas {

    /** One counted use, of {@code amount} bundles. */
    public record Claim(Identifier key, long amount) {
    }

    /** What is left of an allowance for one player; {@code resetAt} is null when it never resets. */
    public record View(long left, int max, Instant resetAt, QuotaSpec.Kind kind) {
    }

    private final Supplier<VariableStore> store;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private volatile Map<Identifier, QuotaSpec> specs = Map.of();

    public ShopQuotas(Supplier<VariableStore> store, Clock clock, Supplier<ZoneId> zone) {
        this.store = store;
        this.clock = clock;
        this.zone = zone;
    }

    /** Replaces the known allowances, for example after the shop files were reloaded. */
    public void replace(Collection<QuotaSpec> next) {
        Map<Identifier, QuotaSpec> map = new LinkedHashMap<>();
        next.forEach(spec -> map.put(spec.key(), spec));
        specs = Map.copyOf(map);
    }

    public Optional<QuotaSpec> spec(Identifier key) {
        return Optional.ofNullable(specs.get(key));
    }

    private VariableContext context(QuotaSpec spec, UUID player) {
        return spec.perPlayer() ? VariableContext.player(player) : VariableContext.GLOBAL;
    }

    private String stored(QuotaSpec spec, UUID player) {
        Result<VariableValue> value = store.get().get(spec.key(), context(spec, player));
        return value.isAccepted() && value.orThrow() instanceof VariableValue.TextValue text ? text.value() : "";
    }

    /** What is left now, or empty for an unknown key. */
    public Optional<View> view(Identifier key, UUID player) {
        QuotaSpec spec = specs.get(key);
        if (spec == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        ZoneId zone = this.zone.get();
        String stored = stored(spec, player);
        long left = spec.left(stored, now, zone);
        Instant reset = spec.used(stored, now, zone) > 0 ? spec.resetAt(now, zone).orElse(null) : null;
        return Optional.of(new View(left, spec.amount(), reset, spec.kind()));
    }

    /** Whether {@code amount} more bundles fit; an unknown key never does. */
    public boolean allows(Identifier key, UUID player, long amount) {
        return view(key, player).map(view -> amount >= 1 && view.left() >= amount).orElse(false);
    }

    /** The claims of the effects of a chain, with {@code times: quantity} already applied; equal keys are summed. */
    public static List<Claim> claims(List<Action.Emit> effects) {
        Map<Identifier, Long> sums = new LinkedHashMap<>();
        for (Action.Emit effect : effects) {
            if (effect.type().equals("quota")) {
                Identifier key = Identifier.parse("key", effect.arguments().get("key")).orThrow();
                sums.merge(key, Long.parseLong(effect.arguments().getOrDefault("amount", "1")), Long::sum);
            }
        }
        List<Claim> claims = new ArrayList<>();
        sums.forEach((key, amount) -> claims.add(new Claim(key, amount)));
        return claims;
    }

    /**
     * Checks every claim without changing anything. A refusal names the first allowance that is short:
     * its problem has the kind in the code ({@code stock}, {@code buy-limit}, {@code sell-limit}) and the
     * bundles left as detail.
     */
    public Result<Boolean> check(UUID player, List<Claim> claims) {
        Instant now = clock.instant();
        ZoneId zone = this.zone.get();
        for (Claim claim : claims) {
            QuotaSpec spec = specs.get(claim.key());
            if (spec == null) {
                return Result.rejected(claim.key().toString(), "unknown-quota", "the limit no longer exists");
            }
            long left = spec.left(stored(spec, player), now, zone);
            if (claim.amount() > left) {
                return Result.rejected(claim.key().toString(), code(spec.kind()), Long.toString(left));
            }
        }
        return Result.accepted(true);
    }

    private static String code(QuotaSpec.Kind kind) {
        return switch (kind) {
            case STOCK -> "stock";
            case BUY_LIMIT -> "buy-limit";
            case SELL_LIMIT -> "sell-limit";
        };
    }

    /**
     * Uses up the claims in one atomic write. Call {@link #check} first; this also re-checks, so it can never
     * exceed an allowance. The returned undo puts the previous counter values back.
     */
    public Result<SideEffects.Undo> apply(UUID player, List<Claim> claims) {
        Result<Boolean> allowed = check(player, claims);
        if (!allowed.isAccepted()) {
            return Result.rejected(allowed.problems());
        }
        if (claims.isEmpty()) {
            return Result.accepted(() -> {
            });
        }
        Instant now = clock.instant();
        ZoneId zone = this.zone.get();
        List<VariableStore.Write> writes = new ArrayList<>();
        List<VariableStore.Write> reverts = new ArrayList<>();
        for (Claim claim : claims) {
            QuotaSpec spec = specs.get(claim.key());
            VariableContext context = context(spec, player);
            String before = stored(spec, player);
            writes.add(new VariableStore.Write(spec.key(), context,
                    VariableValue.text(spec.after(before, claim.amount(), now, zone))));
            reverts.add(new VariableStore.Write(spec.key(), context, before.isEmpty() ? null : VariableValue.text(before)));
        }
        VariableStore target = store.get();
        Result<Integer> applied = target.applyAll(writes);
        if (!applied.isAccepted()) {
            return Result.rejected(applied.problems());
        }
        return Result.accepted(() -> target.applyAll(reverts));
    }

    /**
     * Runs the money and item part of a click together with its limits: refuse when a limit or stock is short,
     * otherwise let {@code world} perform the effects, then write the counters in one atomic write. If that
     * write fails the effects are undone, and after a success the returned undo takes back both.
     *
     * @param effects  the effects with {@code times: quantity} already applied
     * @param refusal  turns the problem of a short allowance into the message shown to the player
     * @param failure  the message shown when the counters could not be written
     */
    public Result<SideEffects.Undo> transact(UUID player, List<Action.Emit> effects, SideEffects world,
                                             java.util.function.Function<com.siberanka.vibecore.core.validation.Problem, String> refusal,
                                             String failure) {
        List<Claim> claims = claims(effects);
        Result<Boolean> allowed = check(player, claims);
        if (!allowed.isAccepted()) {
            return Result.rejected("quota", SideEffects.UNMET, refusal.apply(allowed.problems().getFirst()));
        }
        Result<SideEffects.Undo> moved = world.perform(effects);
        if (!moved.isAccepted()) {
            return moved;
        }
        Result<SideEffects.Undo> counted = apply(player, claims);
        if (!counted.isAccepted()) {
            moved.orThrow().undo();
            return Result.rejected("quota", SideEffects.UNMET, failure);
        }
        return Result.accepted(() -> {
            counted.orThrow().undo();
            moved.orThrow().undo();
        });
    }

    /** Answers the {@code quota} condition and passes everything else to {@code next}. */
    public Facts facts(UUID player, Facts next) {
        return new Facts() {
            @Override
            public Result<Boolean> test(Condition.Fact fact) {
                if (!fact.type().equals("quota")) {
                    return next.test(fact);
                }
                Identifier key = Identifier.parse("key", fact.arguments().get("key")).orThrow();
                long amount = Long.parseLong(fact.arguments().getOrDefault("amount", "1"));
                return Result.accepted(allows(key, player, amount));
            }

            @Override
            public Result<VariableValue> data(String name) {
                return next.data(name);
            }
        };
    }

    /** The text of a placeholder such as {@code left:farm/wheat/buy}, or an empty text for anything unknown. */
    public String text(String reference, UUID player, java.util.function.Function<String, String> lang) {
        int colon = reference.indexOf(':');
        if (colon < 1) {
            return "";
        }
        Identifier key = new Identifier(VariableStore.GENERATED_NAMESPACE, "shop/" + reference.substring(colon + 1));
        Optional<View> view = view(key, player);
        if (view.isEmpty()) {
            return "";
        }
        return switch (reference.substring(0, colon)) {
            case "left" -> Long.toString(view.get().left());
            case "max" -> Integer.toString(view.get().max());
            case "reset" -> {
                if (view.get().resetAt() == null) {
                    yield "";
                }
                long seconds = Math.max(1, Duration.between(clock.instant(), view.get().resetAt()).toSeconds());
                String template = lang.apply("shop.quota.reset");
                yield template == null ? "" : template.replace("{0}", format(seconds));
            }
            default -> "";
        };
    }

    /** Compact remaining time such as {@code 2d 3h}, {@code 5h 12m}, {@code 7m 30s} or {@code 20s}. */
    public static String format(long seconds) {
        long days = seconds / 86400;
        long hours = seconds % 86400 / 3600;
        long minutes = seconds % 3600 / 60;
        long rest = seconds % 60;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        return minutes > 0 ? minutes + "m " + rest + "s" : rest + "s";
    }
}
