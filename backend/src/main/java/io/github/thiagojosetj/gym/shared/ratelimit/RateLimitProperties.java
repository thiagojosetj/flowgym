package io.github.thiagojosetj.gym.shared.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuration properties for in-memory sliding-window rate limiting on public endpoints.
 */
@ConfigurationProperties(prefix = "flowgym.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        boolean trustForwardedFor,
        int authMaxRequests,
        Duration authWindow,
        int publicShareMaxRequests,
        Duration publicShareWindow
) {
    public RateLimitProperties {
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
}
