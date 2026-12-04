package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ClickGateTest {
    @Test
    void rejectsDuplicateInputAndAcceptsAtDebounceBoundary() {
        AtomicLong clock = new AtomicLong(-200);
        ClickGate gate = new ClickGate(clock::get, 150);
        assertTrue(gate.begin(1));
        gate.end();
        assertFalse(gate.begin(1));
        clock.addAndGet(149);
        assertFalse(gate.begin(2));
        clock.incrementAndGet();
        assertFalse(gate.begin(1));
        assertTrue(gate.begin(2));
    }

    @Test
    void inFlightLockOutlastsDebounceAcrossClockWraparound() {
        AtomicLong clock = new AtomicLong(Long.MAX_VALUE - 5);
        ClickGate gate = new ClickGate(clock::get, 150);
        assertTrue(gate.begin(1));
        clock.addAndGet(200);
        assertFalse(gate.begin(2));
        gate.end();
        assertTrue(gate.begin(2));
    }
}
