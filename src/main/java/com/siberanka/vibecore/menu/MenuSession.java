package com.siberanka.vibecore.menu;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * One open menu for one viewer. The session is the inventory's holder, so a
 * click is matched to its session by object identity, never by title or
 * slot number, and a stale inventory from an older session is ignored.
 */
public final class MenuSession implements InventoryHolder {

    private final UUID id = UUID.randomUUID();
    private final UUID viewer;
    private final MenuDefinition menu;
    private final Inventory inventory;
    private final Map<Integer, MenuItem> items;
    private final MenuArguments arguments;
    private int page;
    private int quantity = 1;
    private long lastClickNanos = Long.MIN_VALUE;
    private boolean busy;
    private boolean closed;

    MenuSession(UUID viewer, MenuDefinition menu, Component title, MenuArguments arguments) {
        this.arguments = Objects.requireNonNull(arguments, "arguments");
        this.viewer = Objects.requireNonNull(viewer, "viewer");
        this.menu = Objects.requireNonNull(menu, "menu");
        this.inventory = Bukkit.createInventory(this, menu.size(), title);
        this.items = menu.bySlot();
    }

    public UUID id() {
        return id;
    }

    public UUID viewer() {
        return viewer;
    }

    public MenuArguments arguments() {
        return arguments;
    }

    public MenuDefinition menu() {
        return menu;
    }

    /** The item shown in a slot of this menu on the current page, if any. */
    MenuItem item(int slot) {
        MenuItem fixed = items.get(slot);
        if (fixed != null || menu.pages() == null) {
            return fixed;
        }
        return menu.pages().entryAt(page, slot);
    }

    /** Current page, 0-based. */
    public int page() {
        return page;
    }

    public int pageCount() {
        return menu.pageCount();
    }

    public boolean hasNext() {
        return page < pageCount() - 1;
    }

    public boolean hasPrevious() {
        return page > 0;
    }

    /** Moves to a page by a navigation step; returns whether the page changed. */
    boolean turn(String to) {
        int target = MenuPages.target(page, pageCount(), to);
        boolean changed = target != page;
        page = target;
        return changed;
    }

    /** Amount selector value, from 1 to the menu's {@code max-quantity}. */
    public int quantity() {
        return quantity;
    }

    boolean setQuantity(int value) {
        int bounded = Math.max(1, Math.min(value, menu.maxQuantity()));
        boolean changed = bounded != quantity;
        quantity = bounded;
        return changed;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /**
     * Admits a click when the session is open, no earlier click is still being
     * handled and the debounce interval has passed. Uses the monotonic clock,
     * so wall-clock changes cannot reopen the window.
     */
    boolean tryBeginClick(long nowNanos, long debounceNanos) {
        if (closed || busy || (lastClickNanos != Long.MIN_VALUE && nowNanos - lastClickNanos < debounceNanos)) {
            return false;
        }
        busy = true;
        lastClickNanos = nowNanos;
        return true;
    }

    void endClick() {
        busy = false;
    }

    /** Marks the session closed; returns false when it was already closed. */
    boolean close() {
        if (closed) {
            return false;
        }
        closed = true;
        return true;
    }

    boolean isClosed() {
        return closed;
    }
}
