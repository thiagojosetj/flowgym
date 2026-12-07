package io.github.thiagojosetj.gym.shared.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Configuration properties for in-memory sliding-window rate limiting on public endpoints.
 */
@ConfigurationProperties(prefix = "flowgym.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        List<String> trustedProxies,
        int authMaxRequests,
        Duration authWindow,
        int publicShareMaxRequests,
        Duration publicShareWindow
) {
    public RateLimitProperties {
        trustedProxies = normalizeTrustedProxies(trustedProxies);
        if (authMaxRequests < 1) {
            throw new IllegalArgumentException("flowgym.rate-limit.auth-max-requests must be >= 1.");
        }
        if (publicShareMaxRequests < 1) {
            throw new IllegalArgumentException("flowgym.rate-limit.public-share-max-requests must be >= 1.");
        }
        if (authWindow == null || authWindow.isZero() || authWindow.isNegative()) {
            throw new IllegalArgumentException("flowgym.rate-limit.auth-window must be positive.");
        }
        if (publicShareWindow == null || publicShareWindow.isZero() || publicShareWindow.isNegative()) {
            throw new IllegalArgumentException("flowgym.rate-limit.public-share-window must be positive.");
        }
    }

    private static List<String> normalizeTrustedProxies(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String item : raw) {
            if (item == null) {
                continue;
            }
            for (String part : item.split(",")) {
                String trimmed = part.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                ClientIpResolver.validateTrustedProxy(trimmed);
                if (!result.contains(trimmed)) {
                    result.add(trimmed);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }
}
