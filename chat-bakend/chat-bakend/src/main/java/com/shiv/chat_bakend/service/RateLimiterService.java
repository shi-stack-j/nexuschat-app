package com.shiv.chat_bakend.service;

import com.shiv.chat_bakend.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded, in-memory sliding-window rate limiter for authentication & security endpoints.
 *
 * <p><strong>Deployment Limitation:</strong> Because state is held in JVM memory,
 * this limiter protects a single application instance only. In multi-instance horizontal
 * deployments, rate limiting MUST be enforced with a shared store (e.g., Redis) or
 * at an API gateway/reverse proxy.</p>
 */
@Service
public class RateLimiterService {

    private final int maxEntries;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Autowired
    public RateLimiterService(@Value("${security.rate-limit.max-entries:20000}") int maxEntries) {
        this.maxEntries = Math.max(100, maxEntries);
    }

    public RateLimiterService() {
        this(20_000);
    }

    public void checkAndRecord(String scope, String key, int maxAttempts, long windowSeconds) {
        long nowMs = Instant.now().toEpochMilli();
        checkAndRecordAt(scope, key, maxAttempts, windowSeconds, nowMs);
    }

    public void checkAndRecordAt(String scope, String key, int maxAttempts, long windowSeconds, long nowMs) {
        String safeKey = scope + ":" + (key == null ? "unknown" : key.trim().toLowerCase());
        long windowMs = Math.max(1L, windowSeconds) * 1000L;

        if (buckets.size() >= maxEntries) {
            evictExpired(nowMs, windowMs);
        }

        boolean[] allowed = new boolean[]{false};
        buckets.compute(safeKey, (k, existing) -> {
            Bucket bucket = existing != null ? existing : new Bucket();
            pruneOld(bucket.timestamps, nowMs - windowMs);
            if (bucket.timestamps.size() >= maxAttempts) {
                allowed[0] = false;
                return bucket;
            }
            bucket.timestamps.addLast(nowMs);
            bucket.lastUpdatedMs = nowMs;
            allowed[0] = true;
            return bucket;
        });

        if (!allowed[0]) {
            throw new RateLimitExceededException("Too many attempts. Please wait and try again later.");
        }
    }

    public void resetBucket(String scope, String key) {
        buckets.remove(scope + ":" + (key == null ? "unknown" : key.trim().toLowerCase()));
    }

    private void pruneOld(Deque<Long> timestamps, long cutoffMs) {
        while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoffMs) {
            timestamps.pollFirst();
        }
    }

    private void evictExpired(long nowMs, long windowMs) {
        long cutoffMs = nowMs - windowMs;
        Iterator<Map.Entry<String, Bucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Bucket> entry = it.next();
            if (entry.getValue().lastUpdatedMs <= cutoffMs) {
                it.remove();
            }
        }
        // Hard bound if still at capacity (avoid unbounded memory growth under spray attacks)
        if (buckets.size() >= maxEntries) {
            Iterator<String> overflow = buckets.keySet().iterator();
            int toDrop = Math.max(1, maxEntries / 10);
            int dropped = 0;
            while (overflow.hasNext() && dropped < toDrop) {
                overflow.next();
                overflow.remove();
                dropped++;
            }
        }
    }

    private static final class Bucket {
        private final Deque<Long> timestamps = new ArrayDeque<>();
        private volatile long lastUpdatedMs;
    }
}
