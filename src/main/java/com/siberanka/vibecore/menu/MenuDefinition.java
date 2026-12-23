package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.project.Identifier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Validated inventory menu.
 *
 * @param pages       paginated region, or null when the menu has a single page
 * @param maxQuantity upper bound of the session quantity used by amount selectors (1 to 64)
 * @param background  background id of the resource pack drawn behind the title, or null
 * @param packItems   item ids of the resource pack the menu refers to by bare name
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
        int maxQuantity,
        String background,
        Set<String> packItems) {

    public static final int MAX_QUANTITY = 64;

    public MenuDefinition(Identifier id, String title, int rows, String permission, Condition openCondition,
                          List<Action> onOpen, List<Action> onClose, List<MenuItem> items, List<String> openCommands,
                          MenuPages pages, int maxQuantity, String background) {
        this(id, title, rows, permission, openCondition, onOpen, onClose, items, openCommands, pages, maxQuantity,
                background, Set.of());
    }

    public MenuDefinition(Identifier id, String title, int rows, String permission, Condition openCondition,
                          List<Action> onOpen, List<Action> onClose, List<MenuItem> items, List<String> openCommands) {
        this(id, title, rows, permission, openCondition, onOpen, onClose, items, openCommands, null, MAX_QUANTITY, null, Set.of());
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
        packItems = Set.copyOf(packItems);
        if (maxQuantity < 1 || maxQuantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("maxQuantity must be 1 to " + MAX_QUANTITY);
        }
    }

    MenuDefinition withPackItems(Set<String> items) {
        return new MenuDefinition(id, title, rows, permission, openCondition, onOpen, onClose, this.items,
                openCommands, pages, maxQuantity, background, items);
    }

    /**
     * Whether the title uses the pack font. The legacy retitle of an open inventory drops fonts, so such a
     * menu is reopened instead when its title changes.
     */
    boolean fontTitle() {
        return background != null || title.contains("<glyph:") || title.contains("<space:");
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
