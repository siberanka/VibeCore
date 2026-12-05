package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.variable.VariableValue;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** Answers the page conditions from the menu session and everything else from the viewer's world. */
record SessionFacts(MenuSession session, Facts world) implements Facts {

    /** More than any balance can hold, so an oversized total is simply unaffordable. */
    private static final String IMPOSSIBLE_MONEY = "999999999999";

    @Override
    public Result<Boolean> test(Condition.Fact fact) {
        if (fact.arguments().containsKey("times")) {
            return world.test(scaled(fact));
        }
        if (!fact.type().equals("page")) {
            return world.test(fact);
        }
        return switch (fact.arguments().getOrDefault("is", "")) {
            case "has-next" -> Result.accepted(session.hasNext());
            case "has-previous" -> Result.accepted(session.hasPrevious());
            default -> Result.rejected("page", "unsupported-fact", "unknown page condition");
        };
    }

    /**
     * Applies {@code times: quantity}: the amount is multiplied by the session quantity before the fact is
     * asked. An amount beyond what a single effect may move cannot be had, so it is answered with "no".
     */
    private Condition.Fact scaled(Condition.Fact fact) {
        Map<String, String> arguments = new LinkedHashMap<>(fact.arguments());
        arguments.remove("times");
        int quantity = session.quantity();
        if (fact.type().equals("money")) {
            BigDecimal product = LogicParser.parseMoney(
                    new BigDecimal(arguments.get("amount")).multiply(BigDecimal.valueOf(quantity)).toPlainString());
            arguments.put("amount", product == null ? IMPOSSIBLE_MONEY : product.toPlainString());
        } else {
            long product = Long.parseLong(arguments.getOrDefault("amount", "1")) * quantity;
            long limit = fact.type().equals("quota") ? 64_000_000L : MenuEffect.MAX_ITEMS;
            arguments.put("amount", product > limit ? "2147483647" : Long.toString(product));
        }
        return new Condition.Fact(fact.type(), arguments);
    }

    @Override
    public Result<VariableValue> data(String name) {
        return world.data(name);
    }
}
