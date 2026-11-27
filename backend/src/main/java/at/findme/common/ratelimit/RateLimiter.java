package at.findme.common.ratelimit;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Einfacher In-Memory-Token-Bucket (SEC04/SEC08). Für den Betrieb mehrerer Backend-Instanzen
 * ist ein verteilter Speicher (z. B. Redis) vorzusehen; die Schnittstelle bleibt gleich.
 */
public final class RateLimiter {

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final int maxBuckets;

    public RateLimiter(int maxBuckets) {
        this.maxBuckets = maxBuckets;
    }

    private static final class Bucket {
        double tokens;
        long lastRefillNanos;
        long lastAccessNanos;

        Bucket(double tokens, long now) {
            this.tokens = tokens;
            this.lastRefillNanos = now;
            this.lastAccessNanos = now;
        }
    }

    /**
     * Versucht, ein Token zu entnehmen.
     *
     * @param key        z. B. "contact:" + pseudonymisierte IP
     * @param capacity   maximale Burst-Größe
     * @param perMinute  Nachfüllrate pro Minute
     * @param nowNanos   aktuelle Zeit (System.nanoTime())
     */
    public boolean tryAcquire(String key, int capacity, double perMinute, long nowNanos) {
        if (buckets.size() > maxBuckets) {
            evictIdle(nowNanos);
        }
        Bucket b = buckets.computeIfAbsent(key, k -> new Bucket(capacity, nowNanos));
        synchronized (b) {
            double elapsedMin = (nowNanos - b.lastRefillNanos) / 60_000_000_000.0;
            if (elapsedMin > 0) {
                b.tokens = Math.min(capacity, b.tokens + elapsedMin * perMinute);
                b.lastRefillNanos = nowNanos;
            }
            b.lastAccessNanos = nowNanos;
            if (b.tokens >= 1.0) {
                b.tokens -= 1.0;
                return true;
            }
            return false;
        }
    }

    private void evictIdle(long now) {
        long idle = 30L * 60_000_000_000L;
        Iterator<Map.Entry<String, Bucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Bucket b = it.next().getValue();
            if (now - b.lastAccessNanos > idle) {
                it.remove();
            }
        }
    }

    int size() {
        return buckets.size();
    }
}
