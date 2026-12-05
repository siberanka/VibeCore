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
     */
    public record Naming(String prefix, Identifier hub, boolean openCommands) {
        public static Naming live(Identifier hub) {
            return new Naming("shops/", hub, true);
        }

        public static Naming export(Identifier hub) {
            return new Naming("shop-", hub, false);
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
                documents.put(naming.selector(shop, entry.key()), selector(shop, entry, main));
            }
        }
        Map<String, Object> items = frame(shop.rows(), shop.filler(), naming.hub());
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", shop.title());
        document.put("rows", shop.rows());
        if (shop.permission() != null) {
            document.put("permission", shop.permission());
        }
        if (naming.openCommands() && !shop.openCommands().isEmpty()) {
            document.put("open-command", shop.openCommands());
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
        document.put("items", frame(6, "gray_stained_glass_pane", null));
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
                    "actions", map("left", List.of(emit("type", "open", "menu", hub.toString())))));
        }
        return items;
    }

    // ---- entries

    private static Map<String, Object> entryItem(ShopDefinition shop, ShopDefinition.Entry entry, Naming naming) {
        boolean confirm = shop.confirms(entry);
        int multiplier = shiftMultiplier(shop, entry);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("material", entry.material());
        item.put("amount", entry.amount());
        if (entry.name() != null) {
            item.put("name", entry.name());
        }
        item.put("lore", lore(entry, confirm, multiplier, true, true));
        if (entry.permission() != null) {
            item.put("visible", map("has-permission", entry.permission()));
        }
        List<Object> states = new ArrayList<>();
        for (boolean[] combo : new boolean[][] {{false, false}, {false, true}, {true, false}}) {
            boolean afford = combo[0];
            boolean have = combo[1];
            boolean affordRelevant = entry.buy() != null;
            boolean haveRelevant = entry.sell() != null;
            // flags that do not apply to this entry stay true, so each distinct state is generated once
            if ((!affordRelevant && !afford) || (!haveRelevant && !have)) {
                continue;
            }
            List<Object> conditions = new ArrayList<>();
            if (!afford) {
                conditions.add(map("not", map("has-money", price(entry.buy()))));
            }
            if (!have) {
                conditions.add(map("not", map("has-item", map("material", entry.material(),
                        "amount", entry.amount()))));
            }
            states.add(map("when", conditions.size() == 1 ? conditions.getFirst() : map("all", conditions),
                    "lore", lore(entry, confirm, multiplier, afford, have)));
        }
        if (!states.isEmpty()) {
            item.put("states", states);
        }
        item.put("actions", actions(shop, entry, naming, confirm, multiplier));
        return item;
    }

    /** Bundles bought by shift-left, bounded so one purchase never exceeds the per-effect item limit. */
    static int shiftMultiplier(ShopDefinition shop, ShopDefinition.Entry entry) {
        return Math.max(1, Math.min(shop.shiftMultiplier(), MenuEffect.MAX_ITEMS / entry.amount()));
    }

    private static List<String> lore(ShopDefinition.Entry entry, boolean confirm, int multiplier, boolean afford,
                                     boolean have) {
        List<String> lines = new ArrayList<>(entry.lore());
        if (!lines.isEmpty()) {
            lines.add("");
        }
        String amount = Integer.toString(entry.amount());
        if (entry.buy() != null) {
            lines.add("{lang:shop.lore." + (afford ? "buy" : "buy-short") + "|" + amount + "|" + plain(entry.buy()) + "}");
        }
        if (entry.sell() != null) {
            lines.add("{lang:shop.lore." + (have ? "sell" : "sell-none") + "|" + amount + "|" + plain(entry.sell()) + "}");
        }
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
        if (entry.sell() != null) {
            lines.add("{lang:shop.legend.sell-all}");
        }
        return lines;
    }

    private static Map<String, Object> actions(ShopDefinition shop, ShopDefinition.Entry entry, Naming naming,
                                               boolean confirm, int multiplier) {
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
            actions.put("left", buyChain(shop, entry, 1));
            if (multiplier > 1) {
                actions.put("shift-left", buyChain(shop, entry, multiplier));
            }
        }
        if (entry.sell() != null) {
            actions.put("right", sellChain(shop, entry));
            actions.put("shift-right", sellAllChain(shop, entry));
        }
        return actions;
    }

    private static List<Object> buyChain(ShopDefinition shop, ShopDefinition.Entry entry, int multiplier) {
        BigDecimal total = entry.buy().multiply(BigDecimal.valueOf(multiplier));
        int items = entry.amount() * multiplier;
        List<Object> chain = new ArrayList<>();
        chain.add(emit("type", "money-take", "amount", price(total)));
        chain.add(emit("type", "item-give", "material", entry.material(), "amount", items));
        feedback(chain, shop.feedback().buySound(), "entity.experience_orb.pickup", 1.1,
                message(shop.feedback().buyMessage(), "shop.msg.bought", entry, items, total));
        return chain;
    }

    private static List<Object> sellChain(ShopDefinition shop, ShopDefinition.Entry entry) {
        List<Object> chain = new ArrayList<>();
        chain.add(emit("type", "item-take", "material", entry.material(), "amount", entry.amount()));
        chain.add(emit("type", "money-give", "amount", price(entry.sell())));
        feedback(chain, shop.feedback().sellSound(), "entity.villager.trade", 1.0,
                message(shop.feedback().sellMessage(), "shop.msg.sold", entry, entry.amount(), entry.sell()));
        return chain;
    }

    private static List<Object> sellAllChain(ShopDefinition shop, ShopDefinition.Entry entry) {
        List<Object> chain = new ArrayList<>();
        chain.add(emit("type", "sell-all", "material", entry.material(), "amount", entry.amount(),
                "price", price(entry.sell()), "max", shop.sellAllMax()));
        String text = shop.feedback().sellAllMessage() != null
                ? tokens(shop.feedback().sellAllMessage(), entry, 0, BigDecimal.ZERO)
                : "{lang:shop.msg.sold-all|" + entry.material() + "}";
        feedback(chain, shop.feedback().sellSound(), "entity.villager.trade", 1.0, text);
        return chain;
    }

    private static String message(String override, String key, ShopDefinition.Entry entry, int items, BigDecimal total) {
        return override != null ? tokens(override, entry, items, total)
                : "{lang:" + key + "|" + items + "|" + plain(total) + "|" + entry.material() + "}";
    }

    /** Replaces the owner tokens {@code {amount}}, {@code {price}} and {@code {item}} of a feedback override. */
    private static String tokens(String text, ShopDefinition.Entry entry, int items, BigDecimal total) {
        return text.replace("{amount}", items > 0 ? "{items:" + items + "}" : "")
                .replace("{price}", total.signum() > 0 ? "{cost:" + plain(total) + "}" : "")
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

    private static Map<String, Object> selector(ShopDefinition shop, ShopDefinition.Entry entry, Identifier back) {
        String amount = Integer.toString(entry.amount());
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
        List<String> lore = new ArrayList<>(entry.lore());
        lore.add("{lang:shop.select.quantity|" + amount + "}");
        if (entry.buy() != null) {
            lore.add("{lang:shop.select.total-buy|" + plain(entry.buy()) + "}");
        }
        if (entry.sell() != null) {
            lore.add("{lang:shop.select.total-sell|" + plain(entry.sell()) + "}");
        }
        Map<String, Object> display = map("slot", 13, "material", entry.material(), "amount", entry.amount(), "lore", lore);
        if (entry.name() != null) {
            display.put("name", entry.name());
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
            chain.add(emit("type", "money-take", "amount", price(entry.buy()), "times", "quantity"));
            chain.add(emit("type", "item-give", "material", entry.material(), "amount", entry.amount(),
                    "times", "quantity"));
            feedback(chain, shop.feedback().buySound(), "entity.experience_orb.pickup", 1.1,
                    message(shop.feedback().buyMessage(), "shop.msg.bought", entry, entry.amount(), entry.buy()));
            items.put("buy", map("slot", 29, "material", "emerald", "name", "{lang:shop.select.buy}",
                    "lore", List.of("{lang:shop.select.total|" + amount + "|" + plain(entry.buy()) + "}"),
                    "actions", map("left", chain)));
        }
        if (entry.sell() != null) {
            List<Object> chain = new ArrayList<>();
            chain.add(emit("type", "item-take", "material", entry.material(), "amount", entry.amount(),
                    "times", "quantity"));
            chain.add(emit("type", "money-give", "amount", price(entry.sell()), "times", "quantity"));
            feedback(chain, shop.feedback().sellSound(), "entity.villager.trade", 1.0,
                    message(shop.feedback().sellMessage(), "shop.msg.sold", entry, entry.amount(), entry.sell()));
            items.put("sell", map("slot", 33, "material", "gold_ingot", "name", "{lang:shop.select.sell}",
                    "lore", List.of("{lang:shop.select.total|" + amount + "|" + plain(entry.sell()) + "}"),
                    "actions", map("left", chain)));
        }
        items.put("back", map("slot", 31, "material", "arrow", "name", "{lang:shop.nav.back}",
                "actions", map("left", List.of(emit("type", "open", "menu", back.toString())))));
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema-version", 1);
        document.put("title", "{lang:shop.select.title|" + entry.material() + "}");
        document.put("rows", SELECTOR_ROWS);
        if (shop.permission() != null) {
            document.put("permission", shop.permission());
        }
        document.put("max-quantity", Math.max(1, Math.min(64, MenuEffect.MAX_ITEMS / entry.amount())));
        document.put("items", items);
        return document;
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
