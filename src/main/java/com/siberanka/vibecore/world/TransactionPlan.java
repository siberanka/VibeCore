package com.siberanka.vibecore.world;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.LogicParser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Money and item changes requested by one committed chain, summed per kind.
 * Takes are always checked and performed before gives, so the same chain can
 * sell and buy within one consistent snapshot.
 */
public record TransactionPlan(BigDecimal moneyTake, BigDecimal moneyGive,
                              Map<String, Integer> itemTake, Map<String, Integer> itemGive, List<Sale> sales,
                              Map<String, Payment> currencies) {

    public record Payment(BigDecimal take, BigDecimal give) {
        public static final Payment ZERO = new Payment(BigDecimal.ZERO, BigDecimal.ZERO);

        public Payment plus(Payment other) {
            return new Payment(take.add(other.take), give.add(other.give));
        }
    }

    public TransactionPlan(BigDecimal moneyTake, BigDecimal moneyGive,
                           Map<String, Integer> itemTake, Map<String, Integer> itemGive, List<Sale> sales) {
        this(moneyTake, moneyGive, itemTake, itemGive, sales, Map.of());
    }

    public Payment payment(String currency) {
        return currency.equals("vault") ? new Payment(moneyTake, moneyGive)
                : currencies.getOrDefault(currency, Payment.ZERO);
    }

    private static final int MAX_ITEMS_PER_MATERIAL = 2304;
    /** Problem code of a sale that finds nothing to sell; the detail is the material. */
    public static final String NOTHING_TO_SELL = "nothing-to-sell";

    /**
     * A sale of everything plain the player holds of one material, bounded by
     * {@code max}. {@code price} is paid per {@code bundle} items; the payout
     * is rounded down to two decimals.
     */
    public record Sale(String material, int bundle, BigDecimal price, int max, String currency) {
        public Sale(String material, int bundle, BigDecimal price, int max) {
            this(material, bundle, price, max, "vault");
        }
        public Sale {
            if (bundle < 1 || max < 1 || price.signum() <= 0) {
                throw new IllegalArgumentException("invalid sale");
            }
        }
    }

    public TransactionPlan {
        itemTake = Map.copyOf(itemTake);
        itemGive = Map.copyOf(itemGive);
        sales = List.copyOf(sales);
        currencies = java.util.Collections.unmodifiableMap(new TreeMap<>(currencies));
    }

    public TransactionPlan(BigDecimal moneyTake, BigDecimal moneyGive,
                           Map<String, Integer> itemTake, Map<String, Integer> itemGive) {
        this(moneyTake, moneyGive, itemTake, itemGive, List.of());
    }

    public static TransactionPlan of(List<Action.Emit> effects) {
        BigDecimal take = BigDecimal.ZERO;
        BigDecimal give = BigDecimal.ZERO;
        Map<String, Integer> itemTake = new TreeMap<>();
        Map<String, Integer> itemGive = new TreeMap<>();
        List<Sale> sales = new ArrayList<>();
        Map<String, Payment> currencies = new TreeMap<>();
        for (Action.Emit effect : effects) {
            Map<String, String> arguments = effect.arguments();
            String currency = arguments.getOrDefault("currency", "vault");
            switch (effect.type()) {
                case "money-take", "money-give" -> {
                    BigDecimal amount = LogicParser.parseMoney(arguments.get("amount"));
                    boolean taking = effect.type().equals("money-take");
                    if (!currency.equals("vault")) {
                        currencies.merge(currency, taking ? new Payment(amount, BigDecimal.ZERO)
                                : new Payment(BigDecimal.ZERO, amount), Payment::plus);
                    } else if (taking) {
                        take = take.add(amount);
                    } else {
                        give = give.add(amount);
                    }
                }
                case "item-take" -> itemTake.merge(arguments.get("material"), amount(arguments), TransactionPlan::sum);
                case "item-give" -> itemGive.merge(arguments.get("material"), amount(arguments), TransactionPlan::sum);
                case "sell-all" -> sales.add(new Sale(arguments.get("material"),
                        Integer.parseInt(arguments.get("amount")), LogicParser.parseMoney(arguments.get("price")),
                        Integer.parseInt(arguments.getOrDefault("max", Integer.toString(MAX_ITEMS_PER_MATERIAL))), currency));
                default -> {
                }
            }
        }
        return new TransactionPlan(take, give, itemTake, itemGive, sales, currencies);
    }

    private static int amount(Map<String, String> arguments) {
        return Integer.parseInt(arguments.getOrDefault("amount", "1"));
    }

    private static int sum(int a, int b) {
        return Math.min(MAX_ITEMS_PER_MATERIAL * 4, a + b);
    }

    public boolean empty() {
        return moneyTake.signum() == 0 && moneyGive.signum() == 0 && itemTake.isEmpty() && itemGive.isEmpty()
                && sales.isEmpty() && currencies.isEmpty();
    }

    public boolean touchesMoney() {
        return moneyTake.signum() != 0 || moneyGive.signum() != 0 || !sales.isEmpty() || !currencies.isEmpty();
    }

    public boolean touchesItems() {
        return !itemTake.isEmpty() || !itemGive.isEmpty() || !sales.isEmpty();
    }

    /**
     * Turns the sales into concrete takes and a payout against a snapshot: each
     * sale counts the plain items held, capped at its {@code max}, takes exactly
     * that count and pays {@code price * count / bundle} rounded down to its currency precision. A sale that finds nothing, or would pay nothing, is refused.
     */
    public Result<TransactionPlan> resolveSales(InventoryModel model) {
        return resolveSales(model, currency -> 2);
    }

    public Result<TransactionPlan> resolveSales(InventoryModel model, java.util.function.ToIntFunction<String> decimals) {
        BigDecimal give = moneyGive;
        Map<String, Payment> payments = new TreeMap<>(currencies);
        Map<String, Integer> take = new TreeMap<>(itemTake);
        for (Sale sale : sales) {
            int held = model.count(sale.material()) - take.getOrDefault(sale.material(), 0);
            int count = Math.min(held, sale.max());
            BigDecimal payout = count < 1 ? BigDecimal.ZERO : sale.price().multiply(BigDecimal.valueOf(count))
                    .divide(BigDecimal.valueOf(sale.bundle()), decimals.applyAsInt(sale.currency()), RoundingMode.DOWN);
            if (payout.signum() <= 0) {
                return Result.rejected("sell-all", NOTHING_TO_SELL, sale.material());
            }
            take.merge(sale.material(), count, Integer::sum);
            if (sale.currency().equals("vault")) {
                give = give.add(payout);
            } else {
                payments.merge(sale.currency(), new Payment(BigDecimal.ZERO, payout), Payment::plus);
            }
        }
        return Result.accepted(new TransactionPlan(moneyTake, give, take, itemGive, List.of(), payments));
    }

    /** Why the item part does not fit: a material is missing, or the inventory has no room for it. */
    public record Shortfall(String material, boolean missing) {
    }

    /** Applies the item part to a snapshot; returns the first shortfall, or empty when everything fits. */
    public Optional<Shortfall> applyTo(InventoryModel model) {
        for (Map.Entry<String, Integer> take : itemTake.entrySet()) {
            if (!model.take(take.getKey(), take.getValue())) {
                return Optional.of(new Shortfall(take.getKey(), true));
            }
        }
        for (Map.Entry<String, Integer> give : itemGive.entrySet()) {
            if (!model.give(give.getKey(), give.getValue())) {
                return Optional.of(new Shortfall(give.getKey(), false));
            }
        }
        return Optional.empty();
    }
}
