package com.siberanka.vibecore.pack;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Sliding one-minute window per key. The key table is bounded: when it is full,
 * idle keys are dropped first, and a new key is refused if none can be dropped.
 */
public final class RateLimiter {

    private static final long WINDOW_NANOS = 60_000_000_000L;
    static final int MAX_KEYS = 4096;

    private final int perMinute;
    private final LongSupplier nanoClock;
    private final Map<String, ArrayDeque<Long>> hits = new HashMap<>();

    public RateLimiter(int perMinute, LongSupplier nanoClock) {
        if (perMinute < 1) {
            throw new IllegalArgumentException("perMinute");
        }
        this.perMinute = perMinute;
        this.nanoClock = nanoClock;
    }

    /** Records a request and returns whether it is within the limit. */
    public synchronized boolean tryAcquire(String key) {
        long now = nanoClock.getAsLong();
        ArrayDeque<Long> window = hits.get(key);
        if (window == null) {
            if (hits.size() >= MAX_KEYS) {
                hits.values().removeIf(queue -> queue.isEmpty() || now - queue.peekLast() >= WINDOW_NANOS);
                if (hits.size() >= MAX_KEYS) {
                    return false;
                }
            }
            window = new ArrayDeque<>();
            hits.put(key, window);
        }
        while (!window.isEmpty() && now - window.peekFirst() >= WINDOW_NANOS) {
            window.removeFirst();
        }
        if (window.size() >= perMinute) {
            return false;
        }
        window.addLast(now);
        return true;
    }

    synchronized int trackedKeys() {
        return hits.size();
    }
}
