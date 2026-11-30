package at.findme.common.ratelimit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RateLimiterTest {

    @Test
    void burstThenRefill() {
        RateLimiter limiter = new RateLimiter(1000);
        long t = 0;
        for (int i = 0; i < 3; i++) {
            assertTrue(limiter.tryAcquire("k", 3, 6, t));
        }
        assertFalse(limiter.tryAcquire("k", 3, 6, t));
        // 6/min → nach 10 s ein neues Token
        assertTrue(limiter.tryAcquire("k", 3, 6, t + 10_000_000_000L));
        assertFalse(limiter.tryAcquire("k", 3, 6, t + 10_000_000_000L));
        // andere Schlüssel unabhängig
        assertTrue(limiter.tryAcquire("other", 1, 1, t));
    }
}
