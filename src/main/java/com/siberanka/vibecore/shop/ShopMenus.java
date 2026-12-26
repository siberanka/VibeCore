package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.menu.MenuEffect;
import com.siberanka.vibecore.project.Identifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compiles shops into ordinary menu documents. The result is plain data that
 * passes through the normal {@code MenuParser}, so a generated shop gets the
 * same validation as a hand-written menu and can be exported as editable YAML.
 *
 * <p>Menu ids: the shop {@code shops/farm.yml} becomes {@code vibecore:shops/farm},
 * its amount selector of entry {@code wheat} becomes {@code vibecore:shops/farm/wheat}
 * and the hub is {@code vibecore:shops/hub}.
 */
public final class ShopMenus {

    /** Path of the hub menu below the id prefix; the file {@code shops/hub.yml} configures it. */
    public static final String HUB_PATH = "hub";

    private static final int REGION_COLUMNS = 7;
    private static final int SELECTOR_ROWS = 4;

    private ShopMenus() {
    }

    /**
     * @param prefix        id prefix placed before the shop path, {@code "shops/"} for live shops or {@code "shop-"} for an export
     * @param hub           menu the back button opens, or null when there is no hub
     * @param openCommands  whether the document keeps the shop's open-command (an export must not)
     * @param quotas        whether limits and stock are enforced and shown (an export has neither)
     */
    public record Naming(String prefix, Identifier hub, boolean openCommands, boolean quotas) {
        public static Naming live(Identifier hub) {
            return new Naming("shops/", hub, true, true);
        }

        /** An export keeps no open-command and no limits or stock: those belong to the shop file. */
        public static Naming export(Identifier hub) {
            return new Naming("shop-", hub, false, false);
        }

        Identifier main(ShopDefinition shop) {
            return new Identifier(Identifier.DEFAULT_NAMESPACE, prefix + shop.id().path());
        }

        Identifier selector(ShopDefinition shop, String entry) {
            return new Identifier(Identifier.DEFAULT_NAMESPACE, prefix + shop.id().path() + "/" + entry);
        }
    }

    public static Identifier hubId() {
        return new Identifier(Identifier.DEFAULT_NAMESPACE, "shops/" + HUB_PATH);
    }

    /** The shop's menu first, then one amount selector per entry that uses it. */
    public static Map<Identifier, Map<String, Object>> compile(ShopDefinition shop, Naming naming) {
        Map<Identifier, Map<String, Object>> documents = new LinkedHashMap<>();
        Identifier main = naming.main(shop);
        Map<String, Object> entries = new LinkedHashMap<>();
        for (ShopDefinition.Entry entry : shop.entries()) {
            entries.put(entry.key(), entryItem(shop, entry, naming));
            if (shop.confirms(entry)) {
                documents.put(naming.selector(shop, entry.key()), selector(shop, entry, main, naming));
            }
        }
        Map<String, Object> items = frame(shop.rows(), shop.filler(), naming.hub());
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", currencyText(shop.title(), shop.currency()));
        document.put("rows", shop.rows());
        if (shop.permission() != null) {
            document.put("permission", shop.permission());
        }
        if (naming.openCommands() && !shop.openCommands().isEmpty()) {
            document.put("open-command", shop.openCommands());
        }
        if (shop.background() != null) {
            document.put("background", shop.background());
        }
        document.put("items", items);
        document.put("pages", map("slots", region(shop.rows()), "entries", entries));
        Map<Identifier, Map<String, Object>> ordered = new LinkedHashMap<>();
        ordered.put(main, document);
        ordered.putAll(documents);
        return ordered;
    }

    /** The category menu listing every shop that declares a category. */
    public static Map<String, Object> hub(ShopDefinition.Hub hub, List<ShopDefinition> shops) {
        List<ShopDefinition> listed = new ArrayList<>(shops.stream().filter(shop -> shop.category() != null).toList());
        listed.sort(Comparator.<ShopDefinition>comparingInt(shop -> shop.category().order())
                .thenComparing(shop -> shop.id()));
        Map<String, Object> entries = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        for (ShopDefinition shop : listed) {
            ShopDefinition.Category category = shop.category();
            String key = entryKey(shop.id().path(), used);
            List<String> lore = new ArrayList<>(category.lore());
            lore.add("");
            lore.add("{lang:shop.hub-open}");
            Map<String, Object> entry = map("material", category.icon(), "name", category.name(), "lore", lore);
            if (shop.permission() != null) {
                entry.put("visible", map("has-permission", shop.permission()));
            }
            if (category.model() != null) {
                entry.put("model", category.model());
            }
            entry.put("actions", map("left", List.of(emit("type", "open", "menu",
                    "vibecore:shops/" + shop.id().path()))));
            entries.put(key, entry);
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", hub.title() != null ? hub.title() : "{lang:shop.hub-title}");
        document.put("rows", 6);
        if (hub.permission() != null) {
            document.put("permission", hub.permission());
        }
        if (!hub.openCommands().isEmpty()) {
            document.put("open-command", hub.openCommands());
        }
        if (hub.background() != null) {
            document.put("background", hub.background());
        }
        document.put("items", frame(6, hub.background() == null ? "gray_stained_glass_pane" : null, null));
        document.put("pages", map("slots", region(6), "entries", entries));
        return document;
    }

    private static String entryKey(String path, Set<String> used) {
        String base = path.replaceAll("[^a-z0-9_-]", "-");
        base = base.substring(0, Math.min(base.length(), 28));
        String key = base;
        for (int index = 2; !used.add(key); index++) {
            key = base + "-" + index;
        }
        return key;
    }

    /** Region slots of a paginated shop screen: seven columns on every row except the first and the last. */
    static String region(int rows) {
        List<String> ranges = new ArrayList<>();
        for (int row = 1; row <= rows - 2; row++) {
            ranges.add(row * 9 + 1 + "-" + (row * 9 + REGION_COLUMNS));
        }
        return String.join(",", ranges);
    }

    /** Border plus the navigation row: previous, page counter, next, close and an optional way back to the hub. */
    private static Map<String, Object> frame(int rows, String filler, Identifier hub) {
        int base = rows * 9 - 9;
        Set<Integer> used = new HashSet<>();
        for (int row = 1; row <= rows - 2; row++) {
            for (int column = 1; column <= REGION_COLUMNS; column++) {
                used.add(row * 9 + column);
            }
        }
        List<Integer> nav = new ArrayList<>(List.of(base + 3, base + 4, base + 5, base + 8));
        if (hub != null) {
            nav.add(base);
        }
        used.addAll(nav);
        Map<String, Object> items = new LinkedHashMap<>();
        if (filler != null) {
            List<Integer> border = new ArrayList<>();
            for (int slot = 0; slot < rows * 9; slot++) {
                if (!used.contains(slot)) {
                    border.add(slot);
                }
            }
            items.put("filler", map("slots", border, "material", filler, "name", "<gray> "));
        }
        items.put("previous", map("slot", base + 3, "material", "arrow", "name", "{lang:shop.nav.previous}",
                "states", List.of(map("when", map("not", map("page", "has-previous")), "material", "gray_dye",
                        "name", "{lang:shop.nav.no-previous}")),
                "actions", map("left", List.of(emit("type", "page", "to", "previous")),
                        "shift-left", List.of(emit("type", "page", "to", "first")))));
        items.put("counter", map("slot", base + 4, "material", "paper", "name", "{lang:shop.nav.counter}"));
        items.put("next", map("slot", base + 5, "material", "arrow", "name", "{lang:shop.nav.next}",
                "states", List.of(map("when", map("not", map("page", "has-next")), "material", "gray_dye",
                        "name", "{lang:shop.nav.no-next}")),
                "actions", map("left", List.of(emit("type", "page", "to", "next")),
                        "shift-left", List.of(emit("type", "page", "to", "last")))));
        items.put("close", map("slot", base + 8, "material", "barrier", "name", "{lang:shop.nav.close}",
                "actions", map("left", List.of(emit("type", "close")))));
        if (hub != null) {
            items.put("hub", map("slot", base, "material", "compass", "name", "{lang:shop.nav.hub}",
                    "actions", map("left", List.of(emit("type", "open", "menu", hub.toString(), "page", "return")))));
        }
        return items;
    }

    // ---- entries

    /** How one direction of an entry looks and behaves: as offered, short of money or items, or blocked by a limit. */
    private enum Side { OK, SHORT, BLOCKED }

    private static Map<String, Object> entryItem(ShopDefinition shop, ShopDefinition.Entry entry, Naming naming) {
        boolean confirm = shop.confirms(entry);
        int multiplier = shiftMultiplier(shop, entry);
        List<QuotaSpec> quotas = naming.quotas() ? entry.quotas(shop.id()) : List.of();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("material", entry.material());
        item.put("amount", entry.amount());
        if (entry.name() != null) {
            item.put("name", entry.name());
        }
        if (entry.model() != null) {
            item.put("model", entry.model());
        }
        item.put("lore", lore(shop, entry, quotas, confirm, multiplier, Side.OK, Side.OK));
        if (entry.permission() != null) {
            item.put("visible", map("has-permission", entry.permission()));
        }
        List<Object> states = new ArrayList<>();
        for (Side buy : sides(entry.buy() != null, hasBuyQuota(quotas))) {
            for (Side sell : sides(entry.sell() != null, hasSellQuota(quotas))) {
                if (buy == Side.OK && sell == Side.OK) {
                    continue;
                }
                List<Object> conditions = new ArrayList<>();
                if (entry.buy() != null) {
                    conditions.add(buyWhen(entry, quotas, buy, false));
                }
                if (entry.sell() != null) {
                    conditions.add(sellWhen(entry, quotas, sell, false));
                }
                states.add(map("when", conditions.size() == 1 ? conditions.getFirst() : map("all", conditions),
                        "lore", lore(shop, entry, quotas, confirm, multiplier, buy, sell)));
            }
        }
        if (!states.isEmpty()) {
            item.put("states", states);
        }
        item.put("actions", actions(shop, entry, naming, quotas, confirm, multiplier));
        return item;
    }

    private static List<Side> sides(boolean offered, boolean limited) {
        if (!offered) {
            return List.of(Side.OK);
        }
        return limited ? List.of(Side.OK, Side.SHORT, Side.BLOCKED) : List.of(Side.OK, Side.SHORT);
    }

    private static boolean hasBuyQuota(List<QuotaSpec> quotas) {
        return quotas.stream().anyMatch(spec -> spec.kind() != QuotaSpec.Kind.SELL_LIMIT);
    }

    private static boolean hasSellQuota(List<QuotaSpec> quotas) {
        return quotas.stream().anyMatch(spec -> spec.kind() == QuotaSpec.Kind.SELL_LIMIT);
    }

    /** A condition that holds when every allowance of the side has room for one bundle (or the selector quantity). */
    private static Object quotaOpen(List<QuotaSpec> quotas, boolean selling, boolean times) {
        List<Object> checks = new ArrayList<>();
        for (QuotaSpec spec : quotas) {
            if ((spec.kind() == QuotaSpec.Kind.SELL_LIMIT) == selling) {
                checks.add(times ? map("has-quota", map("key", spec.key().toString(), "times", "quantity"))
                        : map("has-quota", spec.key().toString()));
            }
        }
        return checks.isEmpty() ? null : checks.size() == 1 ? checks.getFirst() : map("all", checks);
    }

    private static Object all(List<Object> conditions) {
        List<Object> present = conditions.stream().filter(java.util.Objects::nonNull).toList();
        return present.size() == 1 ? present.getFirst() : map("all", present);
    }

    /** The condition of one buy side; with {@code times} the amounts scale with the selector quantity. */
    private static Object buyWhen(ShopDefinition.Entry entry, List<QuotaSpec> quotas, Side side, boolean times) {
        Map<String, Object> payment = map("amount", price(entry.buy()));
        if (times) {
            payment.put("times", "quantity");
        }
        if (!ShopCurrency.DEFAULT_ID.equals(entry.currency())) {
            payment.put("currency", entry.currency());
        }
        Object afford = map("has-money", payment);
        Object open = quotaOpen(quotas, false, times);
        return switch (side) {
            case OK -> all(java.util.Arrays.asList(afford, open));
            case SHORT -> all(java.util.Arrays.asList(map("not", afford), open));
            case BLOCKED -> map("not", open);
        };
    }

    private static Object sellWhen(ShopDefinition.Entry entry, List<QuotaSpec> quotas, Side side, boolean times) {
        Map<String, Object> need = map("material", entry.material(), "amount", entry.amount());
        if (times) {
            need.put("times", "quantity");
        }
        Object have = map("has-item", need);
        Object open = quotaOpen(quotas, true, times);
        return switch (side) {
            case OK -> all(java.util.Arrays.asList(have, open));
            case SHORT -> all(java.util.Arrays.asList(map("not", have), open));
            case BLOCKED -> map("not", open);
        };
    }

    /** Bundles bought by shift-left, bounded so one purchase never exceeds the per-effect item limit. */
    static int shiftMultiplier(ShopDefinition shop, ShopDefinition.Entry entry) {
        return Math.max(1, Math.min(shop.shiftMultiplier(), MenuEffect.MAX_ITEMS / entry.amount()));
    }

    /** The reference of an allowance inside {@code {quota:...}} placeholders: its variable path below {@code shop/}. */
    static String reference(QuotaSpec spec) {
        return spec.key().path().substring("shop/".length());
    }

    private static String quotaLine(QuotaSpec spec) {
        String key = switch (spec.kind()) {
            case STOCK -> "stock";
            case BUY_LIMIT -> "limit";
            case SELL_LIMIT -> "sell-limit";
        };
        return "{lang:shop.lore." + key + "|" + reference(spec) + "}";
    }

    private static List<String> lore(ShopDefinition shop, ShopDefinition.Entry entry, List<QuotaSpec> quotas,
                                     boolean confirm, int multiplier, Side buy, Side sell) {
        List<String> lines = new ArrayList<>(entry.lore().stream().map(line -> currencyText(line, entry.currency())).toList());
        if (!lines.isEmpty()) {
            lines.add("");
        }
        String amount = Integer.toString(entry.amount());
        if (entry.buy() != null) {
            String key = switch (buy) {
                case OK -> "buy";
                case SHORT -> "buy-short";
                case BLOCKED -> "buy-blocked";
            };
            lines.add("{lang:shop.lore." + key + "|" + amount + "|" + priceToken(entry.buy(), entry.currency()) + "}");
        }
        if (entry.sell() != null) {
            String key = switch (sell) {
                case OK -> "sell";
                case SHORT -> "sell-none";
                case BLOCKED -> "sell-blocked";
            };
            lines.add("{lang:shop.lore." + key + "|" + amount + "|" + priceToken(entry.sell(), entry.currency()) + "}");
        }
        quotas.forEach(spec -> lines.add(quotaLine(spec)));
        lines.add("");
        if (confirm) {
            lines.add("{lang:shop.legend.choose}");
            return lines;
        }
        if (entry.buy() != null) {
            lines.add("{lang:shop.legend.buy|" + amount + "}");
        }
        if (entry.sell() != null) {
            lines.add("{lang:shop.legend.sell|" + amount + "}");
        }
        if (entry.buy() != null && multiplier > 1) {
            lines.add("{lang:shop.legend.buy-more|" + entry.amount() * multiplier + "}");
        }
        if (entry.sell() != null && !sellAllLimited(quotas)) {
            lines.add("{lang:shop.legend.sell-all}");
        }
        return lines;
    }

    /** A limited sale cannot sell everything at once: how many bundles go is not known until the sale runs. */
    private static boolean sellAllLimited(List<QuotaSpec> quotas) {
        return hasSellQuota(quotas);
    }

    private static Map<String, Object> actions(ShopDefinition shop, ShopDefinition.Entry entry, Naming naming,
                                               List<QuotaSpec> quotas, boolean confirm, int multiplier) {
        Map<String, Object> actions = new LinkedHashMap<>();
        if (confirm) {
            List<Object> open = List.of(emit("type", "open", "menu", naming.selector(shop, entry.key()).toString()));
            actions.put("left", open);
            actions.put("right", open);
            actions.put("shift-left", open);
            actions.put("shift-right", open);
            return actions;
        }
        if (entry.buy() != null) {
            actions.put("left", buyChain(shop, entry, quotas, 1, false));
            if (multiplier > 1) {
                actions.put("shift-left", buyChain(shop, entry, quotas, multiplier, false));
            }
        }
        if (entry.sell() != null) {
            actions.put("right", sellChain(shop, entry, quotas, false));
            if (!sellAllLimited(quotas)) {
                actions.put("shift-right", sellAllChain(shop, entry));
            }
        }
        return actions;
    }

    private static void quotaEmits(List<Object> chain, List<QuotaSpec> quotas, boolean selling, int bundles,
                                   boolean times) {
        for (QuotaSpec spec : quotas) {
            if ((spec.kind() == QuotaSpec.Kind.SELL_LIMIT) == selling) {
                Map<String, Object> arguments = map("type", "quota", "key", spec.key().toString(), "amount", bundles);
                if (times) {
                    arguments.put("times", "quantity");
                }
                chain.add(map("emit", arguments));
            }
        }
    }

    private static List<Object> buyChain(ShopDefinition shop, ShopDefinition.Entry entry, List<QuotaSpec> quotas,
                                         int multiplier, boolean times) {
        BigDecimal total = entry.buy().multiply(BigDecimal.valueOf(multiplier));
        int items = entry.amount() * multiplier;
        List<Object> chain = new ArrayList<>();
        quotaEmits(chain, quotas, false, multiplier, times);
        chain.add(currencyEffect(entry, "type", "money-take", "amount", price(total)));
        chain.add(emit("type", "item-give", "material", entry.material(), "amount", items));
        chain.add(currencyEffect(entry, "type", "shop-trade", "shop", shop.id().path(), "entry", entry.key(), "kind", "buy"));
        feedback(chain, shop.feedback().buySound(), "entity.experience_orb.pickup", 1.1,
                message(shop.feedback().buyMessage(), "shop.msg.bought", entry, items, total));
        return chain;
    }

    private static List<Object> sellChain(ShopDefinition shop, ShopDefinition.Entry entry, List<QuotaSpec> quotas,
                                          boolean times) {
        List<Object> chain = new ArrayList<>();
        quotaEmits(chain, quotas, true, 1, times);
        chain.add(emit("type", "item-take", "material", entry.material(), "amount", entry.amount()));
        chain.add(currencyEffect(entry, "type", "money-give", "amount", price(entry.sell())));
        chain.add(currencyEffect(entry, "type", "shop-trade", "shop", shop.id().path(), "entry", entry.key(), "kind", "sell"));
        feedback(chain, shop.feedback().sellSound(), "entity.villager.trade", 1.0,
                message(shop.feedback().sellMessage(), "shop.msg.sold", entry, entry.amount(), entry.sell()));
        return chain;
    }

    private static List<Object> sellAllChain(ShopDefinition shop, ShopDefinition.Entry entry) {
        List<Object> chain = new ArrayList<>();
        chain.add(currencyEffect(entry, "type", "sell-all", "material", entry.material(), "amount", entry.amount(),
                "price", price(entry.sell()), "max", shop.sellAllMax()));
        chain.add(currencyEffect(entry, "type", "shop-trade", "shop", shop.id().path(), "entry", entry.key(), "kind", "sell-all"));
        String text = shop.feedback().sellAllMessage() != null
                ? tokens(shop.feedback().sellAllMessage(), entry, 0, BigDecimal.ZERO)
                : "{lang:shop.msg.sold-all|" + entry.material() + "}";
        feedback(chain, shop.feedback().sellSound(), "entity.villager.trade", 1.0, text);
        return chain;
    }

    private static String message(String override, String key, ShopDefinition.Entry entry, int items, BigDecimal total) {
        return override != null ? tokens(override, entry, items, total)
                : "{lang:" + key + "|" + items + "|" + priceToken(total, entry.currency()) + "|" + entry.material() + "}";
    }

    /** Replaces the owner tokens {@code {amount}}, {@code {price}} and {@code {item}} of a feedback override. */
    private static String tokens(String text, ShopDefinition.Entry entry, int items, BigDecimal total) {
        return text.replace("{amount}", items > 0 ? "{items:" + items + "}" : "")
                .replace("{price}", total.signum() > 0 ? "{cost:" + priceToken(total, entry.currency()) + "}" : "{sale-total}")
                .replace("{item}", "{item:" + entry.material() + "}");
    }

    private static void feedback(List<Object> chain, String sound, String fallback, double pitch, String text) {
        String key = sound != null ? sound : fallback;
        if (!key.equals("none")) {
            chain.add(emit("type", "sound", "sound", key, "volume", 0.6, "pitch", pitch));
        }
        chain.add(emit("type", "message", "text", text));
    }

    // ---- amount selector

    private static Map<String, Object> selector(ShopDefinition shop, ShopDefinition.Entry entry, Identifier back,
                                                Naming naming) {
        String amount = Integer.toString(entry.amount());
        List<QuotaSpec> quotas = naming.quotas() ? entry.quotas(shop.id()) : List.of();
        Map<String, Object> items = new LinkedHashMap<>();
        if (shop.filler() != null) {
            List<Integer> border = new ArrayList<>();
            Set<Integer> used = Set.of(13, 19, 20, 21, 23, 24, 25, 29, 31, 33);
            for (int slot = 0; slot < SELECTOR_ROWS * 9; slot++) {
                if (!used.contains(slot)) {
                    border.add(slot);
                }
            }
            items.put("filler", map("slots", border, "material", shop.filler(), "name", "<gray> "));
        }
        List<String> lore = new ArrayList<>(entry.lore().stream().map(line -> currencyText(line, entry.currency())).toList());
        lore.add("{lang:shop.select.quantity|" + amount + "}");
        if (entry.buy() != null) {
            lore.add("{lang:shop.select.total-buy|" + priceToken(entry.buy(), entry.currency()) + "}");
        }
        if (entry.sell() != null) {
            lore.add("{lang:shop.select.total-sell|" + priceToken(entry.sell(), entry.currency()) + "}");
        }
        quotas.forEach(spec -> lore.add(quotaLine(spec)));
        Map<String, Object> display = map("slot", 13, "material", entry.material(), "amount", entry.amount(), "lore", lore);
        if (entry.name() != null) {
            display.put("name", entry.name());
        }
        if (entry.model() != null) {
            display.put("model", entry.model());
        }
        items.put("item", display);
        int[] steps = {-64, -16, -1, 1, 16, 64};
        int[] slots = {19, 20, 21, 23, 24, 25};
        for (int index = 0; index < steps.length; index++) {
            int step = steps[index];
            items.put((step < 0 ? "minus-" : "plus-") + Math.abs(step), map("slot", slots[index],
                    "material", step < 0 ? "red_stained_glass_pane" : "lime_stained_glass_pane",
                    "name", "{lang:shop.select." + (step < 0 ? "minus" : "plus") + "|" + Math.abs(step) + "}",
                    "actions", map("left", List.of(emit("type", "quantity", "add", step)))));
        }
        if (entry.buy() != null) {
            List<Object> chain = new ArrayList<>();
            quotaEmits(chain, quotas, false, 1, true);
            chain.add(currencyEffect(entry, "type", "money-take", "amount", price(entry.buy()), "times", "quantity"));
            chain.add(emit("type", "item-give", "material", entry.material(), "amount", entry.amount(),
                    "times", "quantity"));
            chain.add(currencyEffect(entry, "type", "shop-trade", "shop", shop.id().path(), "entry", entry.key(), "kind", "buy"));
            feedback(chain, shop.feedback().buySound(), "entity.experience_orb.pickup", 1.1,
                    message(shop.feedback().buyMessage(), "shop.msg.bought", entry, entry.amount(), entry.buy()));
            Map<String, Object> buy = map("slot", 29, "material", "emerald", "name", "{lang:shop.select.buy}",
                    "lore", List.of("{lang:shop.select.total|" + amount + "|" + priceToken(entry.buy(), entry.currency()) + "}"));
            List<Object> states = new ArrayList<>();
            if (hasBuyQuota(quotas)) {
                states.add(map("when", buyWhen(entry, quotas, Side.BLOCKED, true), "material", "barrier",
                        "name", "{lang:shop.select.buy-blocked}",
                        "lore", List.of("{lang:shop.select.blocked-hint}")));
            }
            states.add(map("when", buyWhen(entry, quotas, Side.SHORT, true), "material", "gray_dye",
                    "name", "{lang:shop.select.buy-short}",
                    "lore", List.of("{lang:shop.select.total|" + amount + "|" + priceToken(entry.buy(), entry.currency()) + "}")));
            buy.put("states", states);
            buy.put("actions", map("left", chain));
            items.put("buy", buy);
        }
        if (entry.sell() != null) {
            List<Object> chain = new ArrayList<>();
            quotaEmits(chain, quotas, true, 1, true);
            chain.add(emit("type", "item-take", "material", entry.material(), "amount", entry.amount(),
                    "times", "quantity"));
            chain.add(currencyEffect(entry, "type", "money-give", "amount", price(entry.sell()), "times", "quantity"));
            chain.add(currencyEffect(entry, "type", "shop-trade", "shop", shop.id().path(), "entry", entry.key(), "kind", "sell"));
            feedback(chain, shop.feedback().sellSound(), "entity.villager.trade", 1.0,
                    message(shop.feedback().sellMessage(), "shop.msg.sold", entry, entry.amount(), entry.sell()));
            Map<String, Object> sell = map("slot", 33, "material", "gold_ingot", "name", "{lang:shop.select.sell}",
                    "lore", List.of("{lang:shop.select.total|" + amount + "|" + priceToken(entry.sell(), entry.currency()) + "}"));
            List<Object> states = new ArrayList<>();
            if (hasSellQuota(quotas)) {
                states.add(map("when", sellWhen(entry, quotas, Side.BLOCKED, true), "material", "barrier",
                        "name", "{lang:shop.select.sell-blocked}",
                        "lore", List.of("{lang:shop.select.blocked-hint}")));
            }
            states.add(map("when", sellWhen(entry, quotas, Side.SHORT, true), "material", "gray_dye",
                    "name", "{lang:shop.select.sell-none}",
                    "lore", List.of("{lang:shop.select.total|" + amount + "|" + priceToken(entry.sell(), entry.currency()) + "}")));
            sell.put("states", states);
            sell.put("actions", map("left", chain));
            items.put("sell", sell);
        }
        items.put("back", map("slot", 31, "material", "arrow", "name", "{lang:shop.nav.back}",
                "actions", map("left", List.of(emit("type", "open", "menu", back.toString(), "page", "return")))));
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", "{lang:shop.select.title|" + entry.material() + "}"
                + (ShopCurrency.DEFAULT_ID.equals(entry.currency()) ? "" : " {currency:" + entry.currency() + "}"));
        document.put("rows", SELECTOR_ROWS);
        if (shop.permission() != null) {
            document.put("permission", shop.permission());
        }
        document.put("max-quantity", Math.max(1, Math.min(64, MenuEffect.MAX_ITEMS / entry.amount())));
        // panel art is drawn for the shop's row count; on a shorter screen it would cover the player inventory
        if (shop.background() != null && shop.rows() == SELECTOR_ROWS) {
            document.put("background", shop.background());
        }
        document.put("items", items);
        return document;
    }

    private static String priceToken(BigDecimal value, String currency) {
        return plain(value) + (ShopCurrency.DEFAULT_ID.equals(currency) ? "" : "/" + currency);
    }

    private static String currencyText(String text, String currency) {
        return text.replace("{currency}", "{currency:" + currency + "}")
                .replaceAll("\\{(price|cost):([0-9.]+)}", "{$1:$2/" + currency + "}");
    }

    private static Map<String, Object> currencyEffect(ShopDefinition.Entry entry, Object... pairs) {
        Map<String, Object> effect = map(pairs);
        if (!ShopCurrency.DEFAULT_ID.equals(entry.currency())) {
            effect.put("currency", entry.currency());
        }
        return map("emit", effect);
    }

    // ---- small helpers

    /** Plain decimal text without trailing zeros, safe inside a placeholder token. */
    static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    /** A price as a YAML number: whole prices stay integers, fractional ones are doubles of at most two decimals. */
    static Object price(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() <= 0 ? (Object) stripped.longValueExact() : (Object) stripped.doubleValue();
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            map.put((String) pairs[index], pairs[index + 1]);
        }
        return map;
    }

    private static Map<String, Object> emit(Object... pairs) {
        return map("emit", map(pairs));
    }
}
