package io.github.thiagojosetj.gym.sharing.web;

import io.github.thiagojosetj.gym.sharing.domain.ShareKind;

import java.time.Instant;

public record ResolvedShareResponse(
        ShareKind kind,
        String code,
        String title,
        boolean includePlannedWeights,
        boolean includeNotes,
        Instant createdAt,
        Instant expiresAt,
        SharedTemplateDto template,
        SharedRoutineDto routine
) {
}
