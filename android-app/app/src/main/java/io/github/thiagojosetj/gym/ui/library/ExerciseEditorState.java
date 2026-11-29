package io.github.thiagojosetj.gym.ui.library;

import androidx.annotation.Nullable;

import java.util.List;

import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;

/** Immutable UI state rendered by {@link ExerciseEditorFragment}. */
public record ExerciseEditorState(
        boolean isNew,
        Status status,
        String name,
        @Nullable String aliases,
        @Nullable String description,
        @Nullable String instructions,
        @Nullable String tips,
        @Nullable String commonMistakes,
        @Nullable String notes,
        TrackingType trackingType,
        LoadBasis loadBasis,
        int implementCount,
        Laterality laterality,
        boolean supportsLoadBasis,
        List<String> primaryMuscleIds,
        List<String> secondaryMuscleIds,
        List<String> equipmentIds,
        List<CustomExerciseDraft.Error> errors) {

    public enum Status {
        LOADING,
        READY,
        SAVING,
        LOAD_FAILED
    }

    public boolean editable() {
        return status == Status.READY;
    }
}
