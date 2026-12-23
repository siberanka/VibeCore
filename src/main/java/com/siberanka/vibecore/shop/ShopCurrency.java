package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableScope;
import com.siberanka.vibecore.variable.VariableType;
import com.siberanka.vibecore.variable.VariableValue;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** A display format and the account or item that holds the currency. */
public record ShopCurrency(String name, String symbol, int decimals, Backing backing) {
    public static final String DEFAULT_ID = "vault";
    public static final ShopCurrency DEFAULT = new ShopCurrency("Money", "", 2, new Vault());

    public sealed interface Backing permits Vault, Variable, Item {}

    public record Vault() implements Backing {}

    public record Variable(Identifier key) implements Backing {}

    public record Item(String material, String exactName) implements Backing {
        public String inventoryKey() {
            return exactName == null ? material : material + ":" + exactName;
        }
    }

    public static boolean validId(String id) {
        return id.matches("[a-z0-9_-]{1,32}");
    }

    public boolean represents(BigDecimal amount) {
        return amount.stripTrailingZeros().scale() <= decimals;
    }

    public static Map<String, ShopCurrency> parse(MapReader section) {
        Map<String, ShopCurrency> result = new LinkedHashMap<>();
        if (section.keys().size() > 64) {
            section.report("", "size-limit", "expected at most 64 currencies");
            return Map.of();
        }
        for (String id : section.keys()) {
            if (!validId(id)) {
                section.report(id, "format", "expected a lower-case currency id");
                continue;
            }
            MapReader currency = section.section(id);
            currency.rejectUnknownKeys(Set.of("name", "format", "backing", "exact-name"));
            String name = currency.text("name", id, 64);
            String raw = currency.text("backing", "", 200);
            String exactName = currency.text("exact-name", null, 64);
            Backing backing = null;
            if (raw.equals("vault")) {
                backing = new Vault();
            } else if (raw.startsWith("variable:")) {
                var key = Identifier.parse("backing", raw.substring("variable:".length()));
                if (key.isAccepted() && raw.substring("variable:".length()).contains(":")) {
                    backing = new Variable(key.orThrow());
                }
            } else if (raw.matches("item:[a-z0-9_]{1,64}")) {
                backing = new Item(raw.substring("item:".length()), exactName);
            }
            if (backing == null || (DEFAULT_ID.equals(id) && !(backing instanceof Vault))) {
                currency.report("backing", "format", "expected vault, variable:<namespace:key> or item:<material>; vault is reserved");
            }
            if (exactName != null && !(backing instanceof Item)) {
                currency.report("exact-name", "format", "only item currencies can specify an exact name");
            }
            MapReader format = currency.section("format");
            format.rejectUnknownKeys(Set.of("symbol", "decimals"));
            String symbol = format.text("symbol", "", 16);
            int decimals = format.integer("decimals", backing instanceof Item ? 0 : 2, 0, backing instanceof Item ? 0 : 2);
            if (backing != null) {
                result.put(id, new ShopCurrency(name, symbol, decimals, backing));
            }
        }
        return Map.copyOf(result);
    }

    public static void validate(Map<String, ShopCurrency> currencies, Map<Identifier, VariableDefinition> variables,
                                Predicate<String> materialExists, List<Problem> problems) {
        currencies.forEach((id, currency) -> {
            String path = "config.yml: shop.currencies." + id + ".backing";
            switch (currency.backing()) {
                case Item item -> {
                    if (!materialExists.test(item.material())) {
                        problems.add(new Problem(path, "unknown-material", "expected a valid item material"));
                    }
                }
                case Variable variable -> {
                    if (!currency.accepts(variables.get(variable.key()))) {
                        problems.add(new Problem(path, "variable", "expected a declared persistent-player number variable with a nonnegative default at this precision"));
                    }
                }
                case Vault ignored -> {}
            }
        });
    }

    public boolean accepts(VariableDefinition definition) {
        return definition != null && definition.type() == VariableType.NUMBER
                && definition.scope() == VariableScope.PERSISTENT_PLAYER
                && definition.defaultValue() instanceof VariableValue.NumberValue value
                && value.value() >= 0 && represents(BigDecimal.valueOf(value.value()));
    }
}
