package io.github.thiagojosetj.gym.domain.sharing;

import org.junit.Test;

import java.time.Instant;

import static org.junit.Assert.assertEquals;

public class ShareLinkStatusTest {

    private static final Instant NOW = Instant.parse("2026-09-21T12:00:00Z");

    @Test
    public void classifiesActiveExpiredAtExactBoundaryAndRevokedWithPrecedence() {
        assertEquals(ShareLinkStatus.ACTIVE, ShareLinkStatus.of(NOW, null, null));
        assertEquals(ShareLinkStatus.ACTIVE, ShareLinkStatus.of(NOW, NOW.plusSeconds(1), null));

        // Expiration takes effect at the exact expiresAt instant (!expiresAt.isAfter(now))
        assertEquals(ShareLinkStatus.EXPIRED, ShareLinkStatus.of(NOW, NOW, null));
        assertEquals(ShareLinkStatus.EXPIRED, ShareLinkStatus.of(NOW, NOW.minusSeconds(60), null));

        assertEquals(ShareLinkStatus.REVOKED, ShareLinkStatus.of(NOW, null, NOW.minusSeconds(10)));
        assertEquals(ShareLinkStatus.REVOKED, ShareLinkStatus.of(NOW, NOW.plusSeconds(60), NOW.minusSeconds(10)));
        // Revocation takes precedence even when the link has also passed its expiration time
        assertEquals(ShareLinkStatus.REVOKED, ShareLinkStatus.of(NOW, NOW.minusSeconds(120), NOW.minusSeconds(10)));
    }
}
