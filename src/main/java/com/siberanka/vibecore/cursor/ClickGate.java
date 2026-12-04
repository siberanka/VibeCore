package com.siberanka.vibecore.cursor;

import java.util.function.LongSupplier;

/** Main-thread click exclusion with a monotonic debounce across session changes. */
final class ClickGate {
    private final LongSupplier clock;
    private final long interval;
    private boolean running;
    private boolean clicked;
    private long lastClick;
    private int lastTick;

    ClickGate(LongSupplier clock, long interval) {
        this.clock = clock;
        this.interval = interval;
    }

    boolean begin(int tick) {
        long now = clock.getAsLong();
        if (running || (clicked && (tick == lastTick || now - lastClick < interval))) {
            return false;
        }
        clicked = true;
        running = true;
        lastClick = now;
        lastTick = tick;
        return true;
    }

    void end() {
        running = false;
    }
}
