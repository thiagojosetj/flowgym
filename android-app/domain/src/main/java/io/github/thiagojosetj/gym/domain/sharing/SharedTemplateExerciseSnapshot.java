package io.github.thiagojosetj.gym.domain.sharing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import io.github.thiagojosetj.gym.domain.model.SideMode;

/**
 * Planned exercise entry inside a shared workout template snapshot.
 */
public record SharedTemplateExerciseSnapshot(
        int position,
        Integer groupPosition,
        int restSeconds,
        String notes,
        SideMode sideMode,
        String techniqueCode,
        SharedExerciseSpec exercise,
        List<SharedSetSnapshot> sets) {

    public SharedTemplateExerciseSnapshot {
        if (position < 0) {
            throw new IllegalArgumentException("position must be >= 0");
        }
        if (restSeconds < 0) {
            restSeconds = 0;
        }
        if (notes != null) {
            String trimmed = notes.trim();
            notes = trimmed.isEmpty() ? null : trimmed;
        }
        Objects.requireNonNull(sideMode, "sideMode is required");
        if (techniqueCode != null) {
            String trimmed = techniqueCode.trim();
            techniqueCode = trimmed.isEmpty() ? null : trimmed;
        }
        Objects.requireNonNull(exercise, "exercise is required");
        if (sets == null || sets.isEmpty()) {
            throw new IllegalArgumentException("exercise must contain at least one set");
        }
        sets = Collections.unmodifiableList(new ArrayList<>(sets));
    }
}
