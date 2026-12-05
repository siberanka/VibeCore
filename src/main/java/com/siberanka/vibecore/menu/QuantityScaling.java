package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.LogicParser;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies the session quantity to effects marked {@code times: quantity}: the
 * amount is multiplied before the transaction is planned, so the amount
 * selector moves exactly what it displays. A product beyond the allowed
 * limits refuses the whole list.
 */
public final class QuantityScaling {

    private QuantityScaling() {
    }

    public static Result<List<Action.Emit>> scale(List<Action.Emit> effects, int quantity) {
        List<Action.Emit> scaled = new ArrayList<>(effects.size());
        for (Action.Emit effect : effects) {
            if (!"quantity".equals(effect.arguments().get("times"))) {
                scaled.add(effect);
                continue;
            }
            Map<String, String> arguments = new LinkedHashMap<>(effect.arguments());
            arguments.remove("times");
            switch (effect.type()) {
                case "money-take", "money-give" -> {
                    BigDecimal amount = LogicParser.parseMoney(arguments.get("amount"));
                    BigDecimal product = amount == null ? null : LogicParser.parseMoney(
                            amount.multiply(BigDecimal.valueOf(quantity)).toPlainString());
                    if (product == null) {
                        return Result.rejected("quantity", "range", "the total price is out of range");
                    }
                    arguments.put("amount", product.toPlainString());
                }
                case "quota" -> {
                    long product = Long.parseLong(arguments.getOrDefault("amount", "1")) * quantity;
                    if (product > 64_000_000L) {
                        return Result.rejected("quantity", "range", "the total amount is out of range");
                    }
                    arguments.put("amount", Long.toString(product));
                }
                case "item-take", "item-give" -> {
                    long product = Long.parseLong(arguments.getOrDefault("amount", "1")) * quantity;
                    if (product > MenuEffect.MAX_ITEMS) {
                        return Result.rejected("quantity", "range", "the total amount is out of range");
                    }
                    arguments.put("amount", Long.toString(product));
                }
                default -> {
                }
            }
            scaled.add(new Action.Emit(effect.type(), arguments));
        }
        return Result.accepted(scaled);
    }
}
