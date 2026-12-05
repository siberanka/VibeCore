package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.project.Identifier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Validated inventory menu.
 *
 * @param pages       paginated region, or null when the menu has a single page
 * @param maxQuantity upper bound of the session quantity used by amount selectors (1 to 64)
 */
public record MenuDefinition(
        Identifier id,
        String title,
        int rows,
        String permission,
        Condition openCondition,
        List<Action> onOpen,
        List<Action> onClose,
        List<MenuItem> items,
        List<String> openCommands,
        MenuPages pages,
        int maxQuantity) {

    public static final int MAX_QUANTITY = 64;

    public MenuDefinition(Identifier id, String title, int rows, String permission, Condition openCondition,
                          List<Action> onOpen, List<Action> onClose, List<MenuItem> items, List<String> openCommands) {
        this(id, title, rows, permission, openCondition, onOpen, onClose, items, openCommands, null, MAX_QUANTITY);
    }

    public MenuDefinition(Identifier id, String title, int rows, String permission, Condition openCondition,
                          List<Action> onOpen, List<Action> onClose, List<MenuItem> items) {
        this(id, title, rows, permission, openCondition, onOpen, onClose, items, List.of());
    }

    public MenuDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        onOpen = List.copyOf(onOpen);
        onClose = List.copyOf(onClose);
        items = List.copyOf(items);
        openCommands = List.copyOf(openCommands);
        if (maxQuantity < 1 || maxQuantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("maxQuantity must be 1 to " + MAX_QUANTITY);
        }
    }

    public int size() {
        return rows * 9;
    }

    /** Number of pages; menus without a paginated region have one. */
    public int pageCount() {
        return pages == null ? 1 : pages.pageCount();
    }

    /** Slot to item lookup of the static items; the parser guarantees each slot has at most one item. */
    public Map<Integer, MenuItem> bySlot() {
        Map<Integer, MenuItem> map = new HashMap<>();
        for (MenuItem item : items) {
            item.slots().forEach(slot -> map.put(slot, item));
        }
        return Map.copyOf(map);
    }

    public Optional<String> permissionNode() {
        return Optional.ofNullable(permission);
    }
}
