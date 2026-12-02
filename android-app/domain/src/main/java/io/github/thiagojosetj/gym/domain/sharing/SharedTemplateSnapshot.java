package io.github.thiagojosetj.gym.domain.sharing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable whitelisted snapshot of a workout template (PRODUCT_SPEC §14).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public record SharedTemplateSnapshot(
        String sourceTemplateId,
        String name,
        String description,
        String notes,
        List<SharedGroupSnapshot> groups,
        List<SharedTemplateExerciseSnapshot> exercises) {

    public SharedTemplateSnapshot {
        if (sourceTemplateId != null) {
            String trimmed = sourceTemplateId.trim();
            sourceTemplateId = trimmed.isEmpty() ? null : trimmed;
        }
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("template name is required");
        }
        name = name.trim();
        description = normalizeOptional(description);
        notes = normalizeOptional(notes);
        groups = groups == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(groups));
        if (exercises == null || exercises.isEmpty()) {
            throw new IllegalArgumentException("shared template must contain at least one exercise");
        }
        exercises = Collections.unmodifiableList(new ArrayList<>(exercises));
    }

    public int totalSetCount() {
        int total = 0;
        for (SharedTemplateExerciseSnapshot ex : exercises) {
            total += ex.sets().size();
        }
        return total;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
