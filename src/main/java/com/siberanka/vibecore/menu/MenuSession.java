package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.project.Identifier;
import java.util.HashMap;
import java.util.List;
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

    /** The menu and page a session was opened from, so a back button can return to the same page. */
    public record Origin(Identifier menu, int page) {
    }

    private final UUID id = UUID.randomUUID();
    private final UUID viewer;
    private final MenuDefinition menu;
    private Inventory inventory;
    private final Map<Integer, MenuItem> items;
    private final MenuArguments arguments;
    private final Origin origin;
    /** Entries the viewer can currently see, in order; the pages are cut from this list, so hidden entries leave no gap. */
    private List<MenuItem> entries;
    /** What is drawn in each slot of the paginated region on the current page; clicks are matched against it. */
    private Map<Integer, MenuItem> drawn = Map.of();
    private int titledPages = 1;
    private int page;
    private int quantity = 1;
    private long lastClickNanos = Long.MIN_VALUE;
    private boolean busy;
    private boolean reopening;
    private boolean closed;
    private boolean form;
    private int formNumber;

    /** Creates the session; the inventory is attached once the first title can be rendered. */
    MenuSession(UUID viewer, MenuDefinition menu, MenuArguments arguments, Origin origin) {
        this.arguments = Objects.requireNonNull(arguments, "arguments");
        this.viewer = Objects.requireNonNull(viewer, "viewer");
        this.menu = Objects.requireNonNull(menu, "menu");
        this.origin = origin;
        this.items = menu.bySlot();
        this.entries = menu.pages() == null ? List.of() : menu.pages().entries();
    }

    /** Creates the inventory with its first title. */
    void attach(Component title) {
        this.inventory = Bukkit.createInventory(this, menu.size(), title);
        this.titledPages = pageCount();
    }

    /** Where this session was opened from, or null when it was opened directly. */
    public Origin origin() {
        return origin;
    }

    /**
     * Replaces the entries the viewer can see. Pages are recut from the new list and the current page is kept
     * inside it.
     */
    void layout(List<MenuItem> visible) {
        this.entries = List.copyOf(visible);
        this.page = MenuPages.clamp(page, pageCount());
        Map<Integer, MenuItem> slots = new HashMap<>();
        if (menu.pages() != null) {
            List<Integer> region = menu.pages().slots();
            for (int position = 0; position < region.size(); position++) {
                long index = (long) page * region.size() + position;
                if (index < entries.size()) {
                    slots.put(region.get(position), entries.get((int) index));
                }
            }
        }
        this.drawn = Map.copyOf(slots);
    }

    /** Whether the number of pages differs from the one the title was last rendered with; resets the mark. */
    boolean pageCountChanged() {
        boolean changed = titledPages != pageCount();
        titledPages = pageCount();
        return changed;
    }

    /** Opens on a 0-based page, kept inside the available pages. */
    void setPage(int target) {
        this.page = MenuPages.clamp(target, pageCount());
    }

    /** Entries currently visible to the viewer. */
    List<MenuItem> entries() {
        return entries;
    }

    Map<Integer, MenuItem> drawn() {
        return drawn;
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
        return drawn.get(slot);
    }

    /** Current page, 0-based. */
    public int page() {
        return page;
    }

    public int pageCount() {
        return menu.pages() == null ? 1 : MenuPages.count(entries.size(), menu.pages().perPage());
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

    /** Marks a pending reopen; returns false when one is already pending. */
    boolean scheduleReopen() {
        if (reopening) {
            return false;
        }
        reopening = true;
        return true;
    }

    void reopened() {
        reopening = false;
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

    /** Whether the menu is shown as a Bedrock form instead of an inventory. */
    boolean form() {
        return form;
    }

    void showAsForm() {
        form = true;
    }

    /** Numbers a new form, which makes every earlier one of this session stale. */
    int nextForm() {
        return ++formNumber;
    }

    /** Whether an answer belongs to the latest form of an open session. */
    boolean awaits(int number) {
        return !closed && number == formNumber;
    }
}
