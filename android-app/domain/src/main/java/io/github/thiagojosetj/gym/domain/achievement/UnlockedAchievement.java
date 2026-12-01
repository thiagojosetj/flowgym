package io.github.thiagojosetj.gym.domain.achievement;

/**
 * Persisted unlock record for a single {@link AchievementTier}. Once unlocked, never revoked when
 * sessions are deleted (PRODUCT_SPEC §18 Q5).
 */
public record UnlockedAchievement(
        String tierId,
        String definitionId,
        long unlockedAtMillis,
        String sessionId) {
}
