package io.github.thiagojosetj.gym.domain.achievement;

/**
 * Display-ready unlocked achievement tier attached to session finish summaries and session
 * details (HIS-01, PRODUCT_SPEC §13).
 */
public record UnlockedBadge(
        String definitionId,
        String tierId,
        String definitionName,
        String tierName,
        int level,
        AchievementCategory category,
        long unlockedAtMillis) {
}
