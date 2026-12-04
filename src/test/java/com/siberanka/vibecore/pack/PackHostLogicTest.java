package com.siberanka.vibecore.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class PackHostLogicTest {

    private static final String HASH = "0123456789abcdef0123456789abcdef01234567";

    @Test
    void publicBaseIsNormalisedAndStrict() {
        assertEquals("http://play.example.com:8163", HostAddress.publicBase("http://play.example.com:8163/").orThrow());
        assertEquals("https://cdn.example.org", HostAddress.publicBase(" https://cdn.example.org ").orThrow());
        assertEquals("http://203.0.113.5:8163", HostAddress.publicBase("http://203.0.113.5:8163").orThrow());
        for (String bad : new String[] {"", "ftp://x.example", "play.example.com", "http://", "http://u:p@x.example",
                "http://x.example/?a=1", "http://x.example/#f", "http://x.example/pack", "http://x .example",
                "http://x.example:99999", "http://x.example?", "javascript:alert(1)"}) {
            assertFalse(HostAddress.publicBase(bad).isAccepted(), bad);
        }
    }

    @Test
    void packUrlIsBasePlusHash() {
        assertEquals("http://h.example:8163/" + HASH + ".zip", HostAddress.packUrl("http://h.example:8163", HASH));
    }

    @Test
    void bindAcceptsOnlyAddressLiterals() {
        assertTrue(HostAddress.validBind("0.0.0.0"));
        assertTrue(HostAddress.validBind("127.0.0.1"));
        assertTrue(HostAddress.validBind("localhost"));
        assertTrue(HostAddress.validBind("::1"));
        assertFalse(HostAddress.validBind("256.1.1.1"));
        assertFalse(HostAddress.validBind("example.com"));
        assertFalse(HostAddress.validBind(""));
    }

    @Test
    void routeMatchesOnlyTheCurrentHashExactly() {
        String path = "/" + HASH + ".zip";
        assertEquals(PackRoute.Outcome.SERVE, PackRoute.resolve("GET", path, HASH));
        assertEquals(PackRoute.Outcome.SERVE_HEAD, PackRoute.resolve("HEAD", path, HASH));
        assertEquals(PackRoute.Outcome.METHOD_NOT_ALLOWED, PackRoute.resolve("POST", path, HASH));
        assertEquals(PackRoute.Outcome.METHOD_NOT_ALLOWED, PackRoute.resolve("DELETE", "/x", HASH));
        for (String other : new String[] {"/", "/config.yml", "/../config.yml", "/%2e%2e/x", path + "/..", path + "/",
                "/" + HASH.toUpperCase() + ".zip", "/%30" + HASH.substring(1) + ".zip", "//" + HASH + ".zip",
                "/" + HASH, "/a/" + HASH + ".zip", ""}) {
            assertEquals(PackRoute.Outcome.NOT_FOUND, PackRoute.resolve("GET", other, HASH), other);
        }
        assertEquals(PackRoute.Outcome.NOT_FOUND, PackRoute.resolve("GET", path, null));
        assertEquals(PackRoute.Outcome.NOT_FOUND, PackRoute.resolve("GET", path, "f".repeat(40)));
    }

    @Test
    void rateLimiterUsesASlidingWindowPerKey() {
        AtomicLong now = new AtomicLong();
        RateLimiter limiter = new RateLimiter(3, now::get);
        assertTrue(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("a"));
        assertFalse(limiter.tryAcquire("a"));
        assertTrue(limiter.tryAcquire("b"));
        now.addAndGet(59_000_000_000L);
        assertFalse(limiter.tryAcquire("a"));
        now.addAndGet(1_000_000_000L);
        assertTrue(limiter.tryAcquire("a"));
    }

    @Test
    void rateLimiterTableStaysBounded() {
        AtomicLong now = new AtomicLong();
        RateLimiter limiter = new RateLimiter(1, now::get);
        for (int index = 0; index < RateLimiter.MAX_KEYS; index++) {
            assertTrue(limiter.tryAcquire("k" + index));
        }
        assertFalse(limiter.tryAcquire("one-too-many"));
        assertEquals(RateLimiter.MAX_KEYS, limiter.trackedKeys());
        now.addAndGet(61_000_000_000L);
        assertTrue(limiter.tryAcquire("one-too-many"));
        assertTrue(limiter.trackedKeys() <= 2);
    }
}
