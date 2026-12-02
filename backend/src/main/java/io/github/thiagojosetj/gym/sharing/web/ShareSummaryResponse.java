package io.github.thiagojosetj.gym.sharing.web;

import io.github.thiagojosetj.gym.sharing.domain.ShareKind;

import java.time.Instant;
import java.util.UUID;

public record ShareSummaryResponse(
        UUID id,
        ShareKind kind,
        String sourceId,
        String title,
        String code,
        String token,
        String shareUrl,
        String deepLinkUrl,
        boolean includePlannedWeights,
        boolean includeNotes,
        Instant createdAt,
        Instant expiresAt,
        Instant revokedAt
) {
}
