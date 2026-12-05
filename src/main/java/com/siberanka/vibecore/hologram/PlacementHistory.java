package com.siberanka.vibecore.hologram;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The last {@value #MAX} placement changes of each player, newest first, kept
 * in memory only. A run of small moves of one placement within a few seconds,
 * such as scrolling the wand, counts as one change.
 */
public final class PlacementHistory {

    public static final int MAX = 10;
    public static final long COALESCE_MILLIS = 5000;

    /** A change that can be reverted. */
    public sealed interface Change permits Change.Placed, Change.Moved, Change.Removed {
        record Placed(HologramPlacements.Placement placement) implements Change {
        }

        record Moved(HologramPlacements.Placement before, HologramPlacements.Placement after) implements Change {
        }

        record Removed(HologramPlacements.Placement placement) implements Change {
        }
    }

    private record Entry(Change change, long millis) {
    }

    private final Map<UUID, Deque<Entry>> history = new HashMap<>();

    public void record(UUID actor, Change change, long nowMillis) {
        Objects.requireNonNull(actor, "actor");
        Deque<Entry> entries = history.computeIfAbsent(actor, key -> new ArrayDeque<>());
        Entry last = entries.peekFirst();
        if (change instanceof Change.Moved moved && last != null && last.change() instanceof Change.Moved earlier
                && earlier.after().id().equals(moved.before().id())
                && nowMillis - last.millis() <= COALESCE_MILLIS) {
            entries.pollFirst();
            entries.addFirst(new Entry(new Change.Moved(earlier.before(), moved.after()), nowMillis));
            return;
        }
        entries.addFirst(new Entry(change, nowMillis));
        while (entries.size() > MAX) {
            entries.pollLast();
        }
    }

    /** Removes and returns the newest change of a player. */
    public Optional<Change> pop(UUID actor) {
        Deque<Entry> entries = history.get(actor);
        if (entries == null || entries.isEmpty()) {
            return Optional.empty();
        }
        Entry entry = entries.pollFirst();
        if (entries.isEmpty()) {
            history.remove(actor);
        }
        return Optional.of(entry.change());
    }

    public int size(UUID actor) {
        Deque<Entry> entries = history.get(actor);
        return entries == null ? 0 : entries.size();
    }

    public void forget(UUID actor) {
        history.remove(actor);
    }
}
