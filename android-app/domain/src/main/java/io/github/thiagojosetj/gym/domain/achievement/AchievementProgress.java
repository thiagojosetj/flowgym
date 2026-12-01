package io.github.thiagojosetj.gym.domain.achievement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Computed progress of one {@link AchievementDefinition} against the user's current metrics and
 * persistent unlock history. Progress is computed on the fly; only unlocks are stored.
 */
public record AchievementProgress(
        AchievementDefinition definition,
        long currentValue,
        List<UnlockedAchievement> unlockedTiers,
        AchievementTier nextTier) {

    public AchievementProgress {
        unlockedTiers = unlockedTiers == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(unlockedTiers));
    }

    public int highestUnlockedLevel() {
        int max = 0;
        for (UnlockedAchievement unlocked : unlockedTiers) {
            for (AchievementTier tier : definition.tiers()) {
                if (tier.id().equals(unlocked.tierId()) && tier.level() > max) {
                    max = tier.level();
                }
            }
        }
        return max;
    }

    public AchievementTier highestUnlockedTier() {
        int max = highestUnlockedLevel();
        for (AchievementTier tier : definition.tiers()) {
            if (tier.level() == max) {
                return tier;
            }
        }
        return null;
    }

    public long latestUnlockMillis() {
        long latest = 0L;
        for (UnlockedAchievement unlocked : unlockedTiers) {
            if (unlocked.unlockedAtMillis() > latest) {
                latest = unlocked.unlockedAtMillis();
            }
        }
        return latest;
    }

    public boolean isUnlocked() {
        return !unlockedTiers.isEmpty();
    }

    public boolean isCompleted() {
        return nextTier == null && !unlockedTiers.isEmpty();
    }

    public int progressPercent() {
        if (nextTier == null) {
            return unlockedTiers.isEmpty() ? 0 : 100;
        }
        if (currentValue <= 0L) {
            return 0;
        }
        long threshold = nextTier.threshold();
        if (currentValue >= threshold) {
            return 100;
        }
        return (int) Math.min(100L, (currentValue * 100L) / threshold);
    }
}
