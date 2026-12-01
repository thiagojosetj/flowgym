package io.github.thiagojosetj.gym.domain.achievement;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Aggregated user history snapshot evaluated by {@link AchievementEvaluator}. Values are strictly
 * derived from persisted workouts without fabricating estimates.
 */
public record AchievementStats(
        int totalCompletedSessions,
        long totalCompletedSets,
        long totalVolumeKg,
        int longestConsistencyStreakDays,
        int longestAdherenceStreakDays,
        int totalPersonalRecords,
        Map<String, Long> maxWeightGramsByExercise) {

    public AchievementStats {
        if (totalCompletedSessions < 0 || totalCompletedSets < 0 || totalVolumeKg < 0
                || longestConsistencyStreakDays < 0 || longestAdherenceStreakDays < 0
                || totalPersonalRecords < 0) {
            throw new IllegalArgumentException("achievement stats must be >= 0");
        }
        maxWeightGramsByExercise = maxWeightGramsByExercise == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new HashMap<>(maxWeightGramsByExercise));
    }

    public static AchievementStats empty() {
        return new AchievementStats(0, 0L, 0L, 0, 0, 0, Collections.emptyMap());
    }
}
