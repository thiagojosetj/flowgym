package io.github.thiagojosetj.gym.domain.achievement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Data-driven achievement definition and its ordered tiers (PRODUCT_SPEC §13, DATABASE.md §3).
 */
public record AchievementDefinition(
        String id,
        String code,
        AchievementCategory category,
        String name,
        String description,
        String iconKey,
        AchievementRuleType ruleType,
        String exerciseId,
        int sortOrder,
        List<AchievementTier> tiers) {

    public AchievementDefinition {
        id = requireNonEmpty(id, "id");
        code = requireNonEmpty(code, "code");
        Objects.requireNonNull(category, "category is required");
        name = requireNonEmpty(name, "name");
        description = requireNonEmpty(description, "description");
        iconKey = requireNonEmpty(iconKey, "iconKey");
        Objects.requireNonNull(ruleType, "ruleType is required");
        exerciseId = exerciseId == null || exerciseId.trim().isEmpty() ? null : exerciseId.trim();
        if (ruleType == AchievementRuleType.EXERCISE_MAX_WEIGHT_GRAMS && exerciseId == null) {
            throw new IllegalArgumentException(
                    "exerciseId is required for EXERCISE_MAX_WEIGHT_GRAMS");
        }
        if (tiers == null || tiers.isEmpty()) {
            throw new IllegalArgumentException("at least one tier is required");
        }
        List<AchievementTier> copy = new ArrayList<>(tiers.size());
        for (AchievementTier tier : tiers) {
            Objects.requireNonNull(tier, "tier must not be null");
            copy.add(tier);
        }
        copy.sort(Comparator.comparingInt(AchievementTier::level));
        tiers = Collections.unmodifiableList(copy);
    }

    private static String requireNonEmpty(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }
}
