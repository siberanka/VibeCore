package com.siberanka.vibecore.shop;

import com.siberanka.vibecore.project.Identifier;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * A validated shop file. {@code id} comes from the file location:
 * {@code shops/farm.yml} is the shop {@code vibecore:farm}.
 *
 * @param permission      node needed to open the shop, or null
 * @param category        hub category, or null when the shop is not listed in the hub
 * @param confirm         whether a click opens the amount selector (entries may override)
 * @param shiftMultiplier bundles bought by shift-left
 * @param sellAllMax      most items one shift-right sale may take
 * @param filler          material of the border, or null for no border
 * @param feedback        owner overrides for messages and sounds
 */
public record ShopDefinition(Identifier id, String title, int rows, String permission, List<String> openCommands,
                             Category category, boolean confirm, int shiftMultiplier, int sellAllMax, String filler,
                             Feedback feedback, List<Entry> entries) {

    /** Largest price of one bundle. */
    public static final BigDecimal MAX_PRICE = new BigDecimal("100000000");
    public static final int MAX_BUNDLE = 64;
    public static final int DEFAULT_SHIFT_MULTIPLIER = 4;
    public static final int MAX_SELL_ALL = 2304;

    public ShopDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        openCommands = List.copyOf(openCommands);
        Objects.requireNonNull(feedback, "feedback");
        entries = List.copyOf(entries);
    }

    /** Hub listing of a shop. {@code order} sorts the hub; lower comes first. */
    public record Category(String name, String icon, int order, List<String> lore) {
        public Category {
            lore = List.copyOf(lore);
        }
    }

    /** Text and sound overrides; null means the bundled, localized default. A sound of "none" is silent. */
    public record Feedback(String buyMessage, String sellMessage, String sellAllMessage, String buySound,
                           String sellSound) {
        public static final Feedback DEFAULT = new Feedback(null, null, null, null, null);
    }

    /**
     * One item for sale. Prices are for one bundle of {@code amount} items;
     * {@code buy} or {@code sell} is null when that direction is not offered.
     */
    public record Entry(String key, String material, int amount, BigDecimal buy, BigDecimal sell, String name,
                        List<String> lore, String permission, Boolean confirm) {
        public Entry {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(material, "material");
            lore = List.copyOf(lore);
            if (buy == null && sell == null) {
                throw new IllegalArgumentException("an entry needs a buy or a sell price");
            }
        }
    }

    /** The hub's own settings from the reserved file {@code shops/hub.yml}. */
    public record Hub(String title, String permission, List<String> openCommands) {
        public Hub {
            openCommands = List.copyOf(openCommands);
        }

        public static final Hub DEFAULT = new Hub(null, null, List.of());
    }

    public boolean confirms(Entry entry) {
        return entry.confirm() != null ? entry.confirm() : confirm;
    }
}
