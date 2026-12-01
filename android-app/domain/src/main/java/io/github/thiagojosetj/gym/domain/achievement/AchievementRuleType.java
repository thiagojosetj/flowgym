package io.github.thiagojosetj.gym.domain.achievement;

/** Supported evaluation metrics for data-driven achievement definitions (PRODUCT_SPEC §13). */
public enum AchievementRuleType {
    TOTAL_SESSIONS,
    TOTAL_SETS_COMPLETED,
    TOTAL_VOLUME_KG,
    CONSISTENCY_STREAK_DAYS,
    ADHERENCE_STREAK_DAYS,
    TOTAL_PERSONAL_RECORDS,
    EXERCISE_MAX_WEIGHT_GRAMS
}
