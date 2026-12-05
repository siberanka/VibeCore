package com.siberanka.vibecore.menu;

import java.util.List;
import java.util.Objects;

/**
 * The paginated region of a menu: the slots entries flow into, in order, and
 * the entries themselves. Page {@code n} (0-based) shows entries
 * {@code [n*k, (n+1)*k)} where {@code k} is the number of region slots.
 */
public record MenuPages(List<Integer> slots, List<MenuItem> entries) {

    /** Largest number of entries one menu may hold. */
    public static final int MAX_ENTRIES = 54 * 20;

    public MenuPages {
        Objects.requireNonNull(slots, "slots");
        slots = List.copyOf(slots);
        entries = List.copyOf(entries);
        if (slots.isEmpty()) {
            throw new IllegalArgumentException("a page region needs at least one slot");
        }
    }

    public int perPage() {
        return slots.size();
    }

    /** Number of pages; an empty region still has one page. */
    public int pageCount() {
        return count(entries.size(), slots.size());
    }

    /** Pages needed for {@code entries} entries with {@code perPage} slots, never less than one. */
    public static int count(int entries, int perPage) {
        if (perPage < 1) {
            throw new IllegalArgumentException("perPage");
        }
        return Math.max(1, (entries + perPage - 1) / perPage);
    }

    /** Keeps a page number inside {@code [0, pageCount)}. */
    public static int clamp(int page, int pageCount) {
        return Math.max(0, Math.min(page, Math.max(1, pageCount) - 1));
    }

    /** The page reached by a navigation step, or the same page when the step leads nowhere. */
    public static int target(int page, int pageCount, String to) {
        return switch (to) {
            case "next" -> clamp(page + 1, pageCount);
            case "previous" -> clamp(page - 1, pageCount);
            case "first" -> 0;
            case "last" -> Math.max(1, pageCount) - 1;
            default -> page;
        };
    }

    /** Entry shown in {@code slot} on {@code page}, or null when the slot is not in the region or is empty. */
    public MenuItem entryAt(int page, int slot) {
        int position = slots.indexOf(slot);
        if (position < 0) {
            return null;
        }
        long index = (long) clamp(page, pageCount()) * perPage() + position;
        return index < entries.size() ? entries.get((int) index) : null;
    }
}
