package io.github.thiagojosetj.gym.domain.sharing;

import java.time.Instant;
import java.util.Objects;

/**
 * Lifecycle status of a published share link evaluated honestly at a point in time
 * (PRODUCT_SPEC §14).
 */
public enum ShareLinkStatus {
    ACTIVE,
    EXPIRED,
    REVOKED;

    /**
     * Derives the link status at {@code now}. Explicit revocation takes precedence over expiration,
     * and expiration takes effect at the exact {@code expiresAt} instant.
     */
    public static ShareLinkStatus of(Instant now, Instant expiresAt, Instant revokedAt) {
        Objects.requireNonNull(now, "now");
        if (revokedAt != null) {
            return REVOKED;
        }
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            return EXPIRED;
        }
        return ACTIVE;
    }
}
