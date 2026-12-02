package io.github.thiagojosetj.gym.domain.sharing;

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
