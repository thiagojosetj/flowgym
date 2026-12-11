package io.github.thiagojosetj.gym.domain.sharing;

import io.github.thiagojosetj.gym.domain.model.Weight;

/**
 * Planned set inside a shared template snapshot (PRODUCT_SPEC §14).
 */
public record SharedSetSnapshot(
        int position,
        Integer targetRepsMin,
        Integer targetRepsMax,
        Long targetWeightGrams,
        Integer targetDurationSeconds,
        Integer restSeconds,
        String techniqueCode) {

    public SharedSetSnapshot {
        if (position < 0) {
            throw new IllegalArgumentException("position must be >= 0");
        }
        if (targetRepsMin != null && targetRepsMin < 0) {
            throw new IllegalArgumentException("targetRepsMin must be >= 0");
        }
        if (targetRepsMax != null && targetRepsMax < 0) {
            throw new IllegalArgumentException("targetRepsMax must be >= 0");
        }
        if (targetRepsMin != null && targetRepsMax != null && targetRepsMin > targetRepsMax) {
            throw new IllegalArgumentException("targetRepsMin must be <= targetRepsMax");
        }
        if (targetWeightGrams != null
                && (targetWeightGrams < -Weight.MAX_ABS_GRAMS || targetWeightGrams > Weight.MAX_ABS_GRAMS)) {
            throw new IllegalArgumentException("targetWeightGrams out of range");
        }
        if (targetDurationSeconds != null && targetDurationSeconds < 0) {
            throw new IllegalArgumentException("targetDurationSeconds must be >= 0");
        }
        if (restSeconds != null && restSeconds < 0) {
            throw new IllegalArgumentException("restSeconds must be >= 0");
        }
        if (techniqueCode != null) {
            String trimmed = techniqueCode.trim();
            techniqueCode = trimmed.isEmpty() ? null : trimmed;
        }
    }

    public SharedSetSnapshot withoutWeight() {
        return new SharedSetSnapshot(
                position,
                targetRepsMin,
                targetRepsMax,
                null,
                targetDurationSeconds,
                restSeconds,
                techniqueCode);
    }
}
