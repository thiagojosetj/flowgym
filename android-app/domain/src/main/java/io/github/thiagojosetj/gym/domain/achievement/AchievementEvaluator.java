package io.github.thiagojosetj.gym.domain.achievement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure achievement evaluation engine (PRODUCT_SPEC §13).
 *
 * <p>Unlocks are monotonic: an already-unlocked tier in {@code existingByTierId} is always kept
 * even if the current computed metric drops after session deletion (PRODUCT_SPEC §18 Q5).
 */
public final class AchievementEvaluator {

    private AchievementEvaluator() {
    }

    public static AchievementEvaluation evaluate(
            List<AchievementDefinition> definitions,
            AchievementStats stats,
            Map<String, UnlockedAchievement> existingByTierId) {
        Objects.requireNonNull(stats, "stats is required");
        if (definitions == null || definitions.isEmpty()) {
            return new AchievementEvaluation(Collections.emptyList(), Collections.emptyList());
        }
        Map<String, UnlockedAchievement> existing = existingByTierId == null
                ? Collections.emptyMap()
                : existingByTierId;

        List<AchievementDefinition> ordered = new ArrayList<>(definitions);
        ordered.sort(Comparator.comparingInt(AchievementDefinition::sortOrder)
                .thenComparing(AchievementDefinition::code));

        List<AchievementProgress> progressList = new ArrayList<>(ordered.size());
        List<AchievementEvaluation.NewlyUnlocked> newlyUnlocked = new ArrayList<>();

        for (AchievementDefinition definition : ordered) {
            long currentValue = metricValue(definition, stats);
            List<UnlockedAchievement> unlockedForDef = new ArrayList<>();
            AchievementTier nextTier = null;

            for (AchievementTier tier : definition.tiers()) {
                UnlockedAchievement prior = existing.get(tier.id());
                if (prior != null) {
                    // PRODUCT_SPEC §18 Q5: unlocked achievements are never revoked.
                    unlockedForDef.add(prior);
                    continue;
                }
                if (currentValue >= tier.threshold()) {
                    newlyUnlocked.add(new AchievementEvaluation.NewlyUnlocked(definition, tier));
                } else if (nextTier == null) {
                    nextTier = tier;
                }
            }

            progressList.add(new AchievementProgress(
                    definition, currentValue, unlockedForDef, nextTier));
        }

        return new AchievementEvaluation(progressList, newlyUnlocked);
    }

    public static long metricValue(AchievementDefinition definition, AchievementStats stats) {
        return switch (definition.ruleType()) {
            case TOTAL_SESSIONS -> stats.totalCompletedSessions();
            case TOTAL_SETS_COMPLETED -> stats.totalCompletedSets();
            case TOTAL_VOLUME_KG -> stats.totalVolumeKg();
            case CONSISTENCY_STREAK_DAYS -> stats.longestConsistencyStreakDays();
            case ADHERENCE_STREAK_DAYS -> stats.longestAdherenceStreakDays();
            case TOTAL_PERSONAL_RECORDS -> stats.totalPersonalRecords();
            case EXERCISE_MAX_WEIGHT_GRAMS -> {
                Long best = stats.maxWeightGramsByExercise().get(definition.exerciseId());
                yield best == null ? 0L : best;
            }
        };
    }
}
