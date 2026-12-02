package io.github.thiagojosetj.gym.shared.ratelimit;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight in-memory sliding-window rate limiter for unauthenticated public endpoints
 * ({@code /api/v1/auth/*} and public share resolution). Bounded in capacity to prevent unbounded
 * heap growth under IP spoofing or flood traffic.
 */
@Component
public class PublicRateLimiter {

    public enum Scope {
        AUTH,
        PUBLIC_SHARE
    }

    public record Decision(boolean allowed, long retryAfterSeconds) {
    }

    static final int MAX_ENTRIES = 10_000;

    private final RateLimitProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public PublicRateLimiter(RateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public Decision tryConsume(Scope scope, String clientKey) {
        if (!properties.enabled()) {
            return new Decision(true, 0);
        }
        int maxRequests = maxRequestsFor(scope);
        long windowMillis = windowMillisFor(scope);
        long nowMs = clock.millis();
        String normalizedKey = scope.name() + ":"
                + (clientKey == null || clientKey.trim().isEmpty() ? "unknown" : clientKey.trim());

        if (buckets.size() >= MAX_ENTRIES && !buckets.containsKey(normalizedKey)) {
            evictExpiredAndOverflow(nowMs);
        }

        Deque<Long> timestamps = buckets.computeIfAbsent(normalizedKey, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long cutoff = nowMs - windowMillis;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.removeFirst();
            }
            if (timestamps.size() < maxRequests) {
                timestamps.addLast(nowMs);
                return new Decision(true, 0);
            }
            long oldest = timestamps.peekFirst();
            long remainingMs = Math.max(1L, (oldest + windowMillis) - nowMs);
            long retryAfterSeconds = Math.max(1L, (remainingMs + 999L) / 1000L);
            return new Decision(false, retryAfterSeconds);
        }
    }

    public void clear() {
        buckets.clear();
    }

    private int maxRequestsFor(Scope scope) {
        return scope == Scope.AUTH
                ? properties.authMaxRequests()
                : properties.publicShareMaxRequests();
    }

    private long windowMillisFor(Scope scope) {
        return scope == Scope.AUTH
                ? properties.authWindow().toMillis()
                : properties.publicShareWindow().toMillis();
    }

    private void evictExpiredAndOverflow(long nowMs) {
        long maxWindowMs = Math.max(
                properties.authWindow().toMillis(),
                properties.publicShareWindow().toMillis());
        long cutoff = nowMs - maxWindowMs;
        Iterator<Map.Entry<String, Deque<Long>>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Deque<Long>> entry = it.next();
            Deque<Long> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst() <= cutoff) {
                    deque.removeFirst();
                }
                if (deque.isEmpty()) {
                    it.remove();
                }
            }
        }
        if (buckets.size() >= MAX_ENTRIES) {
            int toDrop = Math.max(1, MAX_ENTRIES / 10);
            Iterator<String> keyIt = buckets.keySet().iterator();
            while (keyIt.hasNext() && toDrop > 0) {
                keyIt.next();
                keyIt.remove();
                toDrop--;
            }
        }
    }
}
