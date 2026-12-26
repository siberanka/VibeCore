package com.siberanka.vibecore.editor;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/** Collects a long design code sent in numbered parts, per sender, with a timeout and hard caps. */
public final class ImportBuffer {

    public static final int MAX_PARTS = 64;
    private static final int MAX_SENDERS = 16;
    static final long TIMEOUT_MILLIS = 5 * 60 * 1000;

    private static final class Pending {
        private final String[] parts;
        private final long expires;
        private int length;

        private Pending(int total, long expires) {
            this.parts = new String[total];
            this.expires = expires;
        }
    }

    private final Map<String, Pending> pending = new HashMap<>();
    private final LongSupplier clock;

    public ImportBuffer(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * Stores part {@code index} of {@code total} (from 1).
     *
     * @return the whole code once every part arrived, otherwise null
     * @throws DesignCode.Refused when a limit is exceeded; the sender's buffer is dropped then
     */
    public String add(String sender, int index, int total, String chunk) throws DesignCode.Refused {
        long now = clock.getAsLong();
        pending.values().removeIf(entry -> entry.expires <= now);
        if (total < 1 || total > MAX_PARTS || index < 1 || index > total) {
            throw new DesignCode.Refused("parts are numbered 1 to n, with n at most " + MAX_PARTS);
        }
        Pending entry = pending.get(sender);
        if (entry != null && entry.parts.length != total) {
            entry = null;
        }
        if (entry == null) {
            if (!pending.containsKey(sender) && pending.size() >= MAX_SENDERS) {
                throw new DesignCode.Refused("too many imports are in progress; try again in a few minutes");
            }
            entry = new Pending(total, now + TIMEOUT_MILLIS);
            pending.put(sender, entry);
        }
        if (entry.parts[index - 1] != null) {
            entry.length -= entry.parts[index - 1].length();
        }
        entry.parts[index - 1] = chunk;
        entry.length += chunk.length();
        if (entry.length > DesignCode.MAX_CODE) {
            pending.remove(sender);
            throw new DesignCode.Refused("the code is longer than " + DesignCode.MAX_CODE + " characters");
        }
        for (String part : entry.parts) {
            if (part == null) {
                return null;
            }
        }
        pending.remove(sender);
        return String.join("", entry.parts);
    }

    /** How many parts of the sender's import arrived. */
    public int received(String sender) {
        Pending entry = pending.get(sender);
        int count = 0;
        if (entry != null) {
            for (String part : entry.parts) {
                count += part == null ? 0 : 1;
            }
        }
        return count;
    }

    public void clear() {
        pending.clear();
    }
}
