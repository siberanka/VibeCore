package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.core.validation.MapReader;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.menu.MenuPages;
import com.siberanka.vibecore.menu.OpenCommandNames;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.project.MigrationChain;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/**
 * Validates a shop file. Every defect is reported with its path; an invalid
 * shop never replaces a working one.
 *
 * <pre>
 * schema-version: 1
 * title: "&lt;dark_green&gt;Farm shop &lt;gray&gt;({page}/{pages})"
 * rows: 6                          # 3 to 6, default 6
 * permission: vibecore.shop.farm   # optional
 * open-command: [farmshop]         # optional
 * category: {name: "&lt;green&gt;Farm", icon: wheat, slot: 1, lore: ["&lt;gray&gt;Crops"]}   # optional, lists the shop in the hub
 * confirm: false                   # open the amount selector on click
 * shift-multiplier: 4              # bundles bought by shift-left
 * sell-all-max: 2304               # most items one shift-right sale takes
 * filler: gray_stained_glass_pane  # border, or none
 * feedback: {buy-message: ..., sell-message: ..., sell-all-message: ..., buy-sound: ..., sell-sound: ...}
 * entries:
 *   wheat: {material: wheat, amount: 16, buy: 24.0, sell: 8.0, name: ..., lore: [...], permission: ..., confirm: ...,
 *           limit: {amount: 5, per: day, scope: player, sells: false}, stock: {amount: 100, restock: 6h}}
 * </pre>
 */
public final class ShopParser {

    public static final MigrationChain SCHEMA = MigrationChain.of(1, List.of());
    public static final int MAX_TEXT = 512;
    public static final int MAX_ENTRY_LORE = 8;

    private static final Pattern PERMISSION = Pattern.compile("[a-z0-9_.-]{1,128}");
    private static final Pattern MATERIAL = Pattern.compile("[a-z0-9_]{1,64}");
    private static final Pattern KEY = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Pattern SOUND = Pattern.compile("none|([a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final Set<String> ROOT_KEYS = Set.of(MigrationChain.VERSION_KEY, "title", "rows", "permission",
            "open-command", "category", "confirm", "shift-multiplier", "sell-all-max", "filler", "feedback", "entries", "currency",
            "background");
    private static final Set<String> HUB_KEYS = Set.of(MigrationChain.VERSION_KEY, "title", "permission",
            "open-command", "background");
    private static final Set<String> CATEGORY_KEYS = Set.of("name", "icon", "slot", "lore", "model");
    private static final Set<String> FEEDBACK_KEYS = Set.of("buy-message", "sell-message", "sell-all-message",
            "buy-sound", "sell-sound");
    private static final Set<String> ENTRY_KEYS = Set.of("material", "amount", "buy", "sell", "name", "lore",
            "permission", "confirm", "limit", "stock", "currency", "model");
    private static final Set<String> LIMIT_KEYS = Set.of("amount", "per", "scope", "sells");
    private static final Set<String> STOCK_KEYS = Set.of("amount", "restock");

    private final Predicate<String> materialExists;
    private final ToIntFunction<String> maxStack;
    private final Map<String, ShopCurrency> currencies;
    private final List<Problem> problems = new ArrayList<>();

    private ShopParser(Predicate<String> materialExists, ToIntFunction<String> maxStack,
                       Map<String, ShopCurrency> currencies) {
        this.currencies = currencies;
        this.materialExists = materialExists;
        this.maxStack = maxStack;
    }

    /**
     * @param materialExists checks that a lower-case material key names a usable item on this server
     * @param maxStack       largest stack size of a material key
     */
    public static Result<ShopDefinition> parse(Identifier id, Map<String, ?> document,
                                               Predicate<String> materialExists, ToIntFunction<String> maxStack) {
        return parse(id, document, materialExists, maxStack, Map.of());
    }

    public static Result<ShopDefinition> parse(Identifier id, Map<String, ?> document,
                                               Predicate<String> materialExists, ToIntFunction<String> maxStack,
                                               Map<String, ShopCurrency> currencies) {
        Result<Map<String, Object>> migrated = SCHEMA.migrate(document);
        if (!migrated.isAccepted()) {
            return Result.rejected(migrated.problems());
        }
        ShopParser parser = new ShopParser(materialExists, maxStack, currencies);
        ShopDefinition shop = parser.shop(id, migrated.orThrow());
        return parser.problems.isEmpty() ? Result.accepted(shop) : Result.rejected(parser.problems);
    }

    /** Parses the reserved file {@code shops/hub.yml}. */
    public static Result<ShopDefinition.Hub> parseHub(Map<String, ?> document) {
        Result<Map<String, Object>> migrated = SCHEMA.migrate(document);
        if (!migrated.isAccepted()) {
            return Result.rejected(migrated.problems());
        }
        ShopParser parser = new ShopParser(key -> true, key -> 64, Map.of());
        MapReader root = MapReader.root(migrated.orThrow());
        root.rejectUnknownKeys(HUB_KEYS);
        String title = root.text("title", MAX_TEXT).orElse(null);
        String permission = parser.permission(root);
        String background = root.text("background", MAX_TEXT).orElse(null);
        parser.problems.addAll(root.problems());
        List<String> commands = parser.openCommands(migrated.orThrow().get("open-command"));
        return parser.problems.isEmpty() ? Result.accepted(new ShopDefinition.Hub(title, permission, commands, background))
                : Result.rejected(parser.problems);
    }

    private ShopDefinition shop(Identifier id, Map<String, Object> document) {
        MapReader root = MapReader.root(document);
        root.rejectUnknownKeys(ROOT_KEYS);
        String title = root.text("title", "{lang:shop.default-title}", MAX_TEXT);
        int rows = root.integer("rows", 6, 3, 6);
        String permission = permission(root);
        boolean confirm = root.bool("confirm", false);
        int shift = root.integer("shift-multiplier", ShopDefinition.DEFAULT_SHIFT_MULTIPLIER, 1, 16);
        int sellAllMax = root.integer("sell-all-max", ShopDefinition.MAX_SELL_ALL, 1, ShopDefinition.MAX_SELL_ALL);
        String background = root.text("background", MAX_TEXT).orElse(null);
        // a background is meant to be seen, so there is no border unless one is asked for
        String filler = background != null && !root.has("filler") ? null : filler(root);
        String currency = currency(root, ShopCurrency.DEFAULT_ID);
        problems.addAll(root.problems());
        List<String> commands = openCommands(document.get("open-command"));
        ShopDefinition.Category category = category(document.get("category"));
        ShopDefinition.Feedback feedback = feedback(document.get("feedback"));
        List<ShopDefinition.Entry> entries = entries(document.get("entries"), currency);
        for (ShopDefinition.Entry entry : entries) {
            if ((entry.limit() != null || entry.stock() != null) && !QuotaSpec.keyFits(id, entry.key())) {
                problems.add(new Problem("entries." + entry.key(), "too-long",
                        "the shop and entry names are too long to store a limit or stock"));
            }
        }
        return new ShopDefinition(id, title, rows, permission, commands, category, confirm, shift, sellAllMax, filler,
                feedback, entries, currency, background);
    }

    private String permission(MapReader root) {
        String permission = root.text("permission", MAX_TEXT).orElse(null);
        if (permission != null && !PERMISSION.matcher(permission).matches()) {
            root.report("permission", "format", "permission must match [a-z0-9_.-]{1,128}");
            return null;
        }
        return permission;
    }

    private String filler(MapReader root) {
        String filler = root.text("filler", "gray_stained_glass_pane", 64);
        if (filler.equals("none")) {
            return null;
        }
        if (!MATERIAL.matcher(filler).matches() || !materialExists.test(filler)) {
            root.report("filler", "unknown-material", "'" + filler + "' is not an item here; use a material or none");
            return null;
        }
        return filler;
    }

    private List<String> openCommands(Object raw) {
        if (raw == null) {
            return List.of();
        }
        List<?> entries = raw instanceof List<?> list ? list : List.of(raw);
        if (entries.size() > OpenCommandNames.MAX_PER_MENU) {
            problems.add(new Problem("open-command", "size-limit", "at most " + OpenCommandNames.MAX_PER_MENU + " commands"));
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (Object entry : entries) {
            if (!(entry instanceof String name) || !OpenCommandNames.validName(name)) {
                problems.add(new Problem("open-command", "format", "commands must match [a-z0-9_-]{1,32}, without a slash"));
            } else if (names.contains(name)) {
                problems.add(new Problem("open-command", "duplicate", "'" + name + "' is listed twice"));
            } else {
                names.add(name);
            }
        }
        return names;
    }

    private ShopDefinition.Category category(Object raw) {
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof Map<?, ?> section)) {
            problems.add(new Problem("category", "type", "expected a section with name, icon and slot"));
            return null;
        }
        MapReader reader = MapReader.root(copy(section));
        reader.rejectUnknownKeys(CATEGORY_KEYS);
        String name = reader.text("name", MAX_TEXT).orElse(null);
        if (name == null) {
            reader.report("name", "missing", "a category needs a name");
        }
        String icon = reader.text("icon", 64).orElse("chest");
        if (!MATERIAL.matcher(icon).matches() || !materialExists.test(icon)) {
            reader.report("icon", "unknown-material", "'" + icon + "' is not an item here");
        }
        int order = reader.integer("slot", 0, 0, 999);
        List<String> lore = loreLines(reader, copy(section).get("lore"), 4);
        String model = reader.text("model", 200).orElse(null);
        for (Problem problem : reader.problems()) {
            problems.add(new Problem("category." + problem.path(), problem.code(), problem.detail()));
        }
        return name == null ? null : new ShopDefinition.Category(name, icon, order, lore, model);
    }

    private ShopDefinition.Feedback feedback(Object raw) {
        if (raw == null) {
            return ShopDefinition.Feedback.DEFAULT;
        }
        if (!(raw instanceof Map<?, ?> section)) {
            problems.add(new Problem("feedback", "type", "expected a section of messages and sounds"));
            return ShopDefinition.Feedback.DEFAULT;
        }
        MapReader reader = MapReader.root(copy(section));
        reader.rejectUnknownKeys(FEEDBACK_KEYS);
        String buy = reader.text("buy-message", MAX_TEXT).orElse(null);
        String sell = reader.text("sell-message", MAX_TEXT).orElse(null);
        String sellAll = reader.text("sell-all-message", MAX_TEXT).orElse(null);
        String buySound = sound(reader, "buy-sound");
        String sellSound = sound(reader, "sell-sound");
        for (Problem problem : reader.problems()) {
            problems.add(new Problem("feedback." + problem.path(), problem.code(), problem.detail()));
        }
        return new ShopDefinition.Feedback(buy, sell, sellAll, buySound, sellSound);
    }

    private String sound(MapReader reader, String key) {
        String sound = reader.text(key, 128).orElse(null);
        if (sound != null && !SOUND.matcher(sound).matches()) {
            reader.report(key, "format", "expected a sound key such as ui.button.click, or none");
            return null;
        }
        return sound;
    }

    private String currency(MapReader reader, String fallback) {
        String id = reader.text("currency", fallback, 32);
        if (!ShopCurrency.DEFAULT_ID.equals(id) && !currencies.containsKey(id)) {
            reader.report("currency", "unknown-currency", "currency " + id + " is not declared in config.yml");
            return fallback;
        }
        return id;
    }

    private List<ShopDefinition.Entry> entries(Object raw, String currency) {
        if (!(raw instanceof Map<?, ?> section) || section.isEmpty()) {
            problems.add(new Problem("entries", raw == null ? "missing" : "type",
                    "expected a section with at least one entry"));
            return List.of();
        }
        if (section.size() > MenuPages.MAX_ENTRIES) {
            problems.add(new Problem("entries", "size-limit", "more than " + MenuPages.MAX_ENTRIES + " entries"));
            return List.of();
        }
        List<ShopDefinition.Entry> entries = new ArrayList<>();
        for (Map.Entry<?, ?> entry : section.entrySet()) {
            String key = String.valueOf(entry.getKey());
            String path = "entries." + key;
            if (!KEY.matcher(key).matches()) {
                problems.add(new Problem(path, "format", "entry keys must match [a-z0-9_-]{1,32}"));
                continue;
            }
            ShopDefinition.Entry parsed = entry(key, path, entry.getValue(), currency);
            if (parsed != null) {
                entries.add(parsed);
            }
        }
        return entries;
    }

    private ShopDefinition.Entry entry(String key, String path, Object raw, String inheritedCurrency) {
        if (!(raw instanceof Map<?, ?> rawSection)) {
            problems.add(new Problem(path, "type", "expected an entry section"));
            return null;
        }
        Map<String, Object> section = copy(rawSection);
        int before = problems.size();
        MapReader reader = MapReader.root(section);
        reader.rejectUnknownKeys(ENTRY_KEYS);
        String material = null;
        if (!(section.get("material") instanceof String text) || !MATERIAL.matcher(text).matches()) {
            reader.report("material", "format", "expected a lower-case material key");
        } else if (!materialExists.test(text)) {
            reader.report("material", "unknown-material", "'" + text + "' is not an item here");
        } else {
            material = text;
        }
        int stack = material == null ? ShopDefinition.MAX_BUNDLE
                : Math.max(1, Math.min(ShopDefinition.MAX_BUNDLE, maxStack.applyAsInt(material)));
        int amount = reader.integer("amount", 1, 1, ShopDefinition.MAX_BUNDLE);
        if (amount > stack) {
            reader.report("amount", "range", "amount must not exceed the stack size of " + material + " (" + stack + ")");
        }
        BigDecimal buy = price(reader, section, "buy");
        BigDecimal sell = price(reader, section, "sell");
        String currency = currency(reader, inheritedCurrency);
        var definition = currencies.getOrDefault(currency, ShopCurrency.DEFAULT);
        if (buy != null && !definition.represents(buy)) {
            reader.report("buy", "precision", "price exceeds the precision of " + currency);
        }
        if (sell != null && !definition.represents(sell)) {
            reader.report("sell", "precision", "price exceeds the precision of " + currency);
        }
        if (!section.containsKey("buy") && !section.containsKey("sell")) {
            reader.report("buy", "missing", "set a buy price, a sell price or both");
        }
        String name = reader.text("name", MAX_TEXT).orElse(null);
        List<String> lore = loreLines(reader, section.get("lore"), MAX_ENTRY_LORE);
        String permission = permission(reader);
        Boolean confirm = section.get("confirm") == null ? null : reader.bool("confirm", false);
        ShopDefinition.Limit limit = limit(reader, section.get("limit"), buy, sell);
        ShopDefinition.Stock stock = stock(reader, section.get("stock"), buy);
        String model = reader.text("model", 200).orElse(null);
        for (Problem problem : reader.problems()) {
            problems.add(new Problem(path + "." + problem.path(), problem.code(), problem.detail()));
        }
        if (problems.size() != before || material == null || (buy == null && sell == null)) {
            return null;
        }
        return new ShopDefinition.Entry(key, material, amount, buy, sell, name, lore, permission, confirm, limit,
                stock, currency, model);
    }

    private ShopDefinition.Limit limit(MapReader entry, Object raw, BigDecimal buy, BigDecimal sell) {
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof Map<?, ?> rawSection)) {
            entry.report("limit", "type", "expected a section with amount, per and scope");
            return null;
        }
        MapReader reader = MapReader.root(copy(rawSection));
        reader.rejectUnknownKeys(LIMIT_KEYS);
        int amount = reader.integer("amount", 1, 1, QuotaSpec.MAX_AMOUNT);
        if (!copy(rawSection).containsKey("amount")) {
            reader.report("amount", "missing", "a limit needs an amount of bundles");
        }
        String per = reader.text("per", "day", 16);
        QuotaPeriod period = QuotaPeriod.named(per).orElse(null);
        if (period == null) {
            reader.report("per", "format", "use day, week or forever");
        }
        String scope = reader.text("scope", "player", 16);
        if (!scope.equals("player") && !scope.equals("server")) {
            reader.report("scope", "format", "use player or server");
        }
        boolean sells = reader.bool("sells", false);
        if (sells && sell == null) {
            reader.report("sells", "no-sell-price", "the entry has no sell price to limit");
        }
        if (!sells && buy == null) {
            reader.report("amount", "no-buy-price", "the entry has no buy price; set sells: true to limit sales");
        }
        for (Problem problem : reader.problems()) {
            entry.report("limit." + problem.path(), problem.code(), problem.detail());
        }
        return reader.hasProblems() || period == null ? null
                : new ShopDefinition.Limit(amount, period, scope.equals("player"), sells);
    }

    private ShopDefinition.Stock stock(MapReader entry, Object raw, BigDecimal buy) {
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof Map<?, ?> rawSection)) {
            entry.report("stock", "type", "expected a section with amount and restock");
            return null;
        }
        Map<String, Object> section = copy(rawSection);
        MapReader reader = MapReader.root(section);
        reader.rejectUnknownKeys(STOCK_KEYS);
        int amount = reader.integer("amount", 1, 1, QuotaSpec.MAX_AMOUNT);
        if (!section.containsKey("amount")) {
            reader.report("amount", "missing", "a stock needs an amount of bundles");
        }
        java.time.Duration restock = null;
        if (section.containsKey("restock")) {
            restock = QuotaPeriod.parseDuration(String.valueOf(section.get("restock"))).orElse(null);
            if (restock == null) {
                reader.report("restock", "format", "expected a duration such as 30m, 6h or 1d, from 1 minute to 366 days");
            }
        }
        if (buy == null) {
            reader.report("amount", "no-buy-price", "a stock only counts purchases, but the entry has no buy price");
        }
        for (Problem problem : reader.problems()) {
            entry.report("stock." + problem.path(), problem.code(), problem.detail());
        }
        return reader.hasProblems() ? null : new ShopDefinition.Stock(amount, restock);
    }

    private List<String> loreLines(MapReader reader, Object raw, int max) {
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof List<?> list) || list.size() > max) {
            reader.report("lore", "type", "expected at most " + max + " lines of text");
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        for (Object line : list) {
            if (!(line instanceof String text) || text.length() > MAX_TEXT) {
                reader.report("lore", "type", "expected lines of text of at most " + MAX_TEXT + " characters");
                return List.of();
            }
            lines.add(text);
        }
        return lines;
    }

    /** A price must be positive, finite, have at most two decimals and not exceed {@link ShopDefinition#MAX_PRICE}. */
    private BigDecimal price(MapReader reader, Map<String, Object> section, String key) {
        Object raw = section.get(key);
        if (raw == null) {
            return null;
        }
        BigDecimal price = raw instanceof Number || raw instanceof String ? LogicParser.parseMoney(raw) : null;
        if (price == null || price.compareTo(ShopDefinition.MAX_PRICE) > 0) {
            reader.report(key, "range", "expected a positive price up to " + ShopDefinition.MAX_PRICE.toPlainString()
                    + " with at most two decimals");
            return null;
        }
        return price;
    }

    private static Map<String, Object> copy(Map<?, ?> source) {
        Map<String, Object> copy = new LinkedHashMap<>();
        source.forEach((key, value) -> copy.put(String.valueOf(key), value));
        return copy;
    }
}
