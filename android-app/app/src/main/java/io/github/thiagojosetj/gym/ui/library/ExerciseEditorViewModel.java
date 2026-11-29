package io.github.thiagojosetj.gym.ui.library;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.ExerciseRepository;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.Equipment;
import io.github.thiagojosetj.gym.domain.library.MuscleGroup;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.ui.library.ExerciseEditorState.Status;

/**
 * Owns the {@link CustomExerciseDraft} while creating or editing a custom exercise (PRODUCT_SPEC LIB-06).
 *
 * <p>Validation errors stay hidden until the user taps Save, then update live as fields are fixed.
 */
public final class ExerciseEditorViewModel extends ViewModel {

    public enum EditorEvent {
        SAVED,
        SAVE_FAILED
    }

    private final ExerciseRepository exercises;
    private final LiveData<List<MuscleGroup>> muscleGroups;
    private final LiveData<List<Equipment>> equipment;
    private final MutableLiveData<ExerciseEditorState> state = new MutableLiveData<>();
    private final MutableLiveData<Event<EditorEvent>> events = new MutableLiveData<>();

    @Nullable
    private CustomExerciseDraft draft;
    private Status status;
    private boolean showErrors;

    public ExerciseEditorViewModel(ExerciseRepository exercises, IdGenerator ids,
                                   @Nullable String exerciseId) {
        this.exercises = exercises;
        this.muscleGroups = exercises.observeMuscleGroups();
        this.equipment = exercises.observeEquipment();
        if (exerciseId == null) {
            this.draft = CustomExerciseDraft.newExercise(ids);
            this.status = Status.READY;
            publish();
        } else {
            this.status = Status.LOADING;
            publish();
            exercises.loadDraft(exerciseId, loaded -> {
                this.draft = loaded;
                this.status = Status.READY;
                publish();
            }, error -> {
                this.status = Status.LOAD_FAILED;
                publish();
            });
        }
    }

    public LiveData<ExerciseEditorState> state() {
        return state;
    }

    public LiveData<Event<EditorEvent>> events() {
        return events;
    }

    public LiveData<List<MuscleGroup>> muscleGroups() {
        return muscleGroups;
    }

    public LiveData<List<Equipment>> equipment() {
        return equipment;
    }

    public boolean hasUnsavedChanges() {
        return draft != null && draft.isModified();
    }

    public void rename(String name) {
        if (editable()) {
            draft.rename(name);
            publish();
        }
    }

    public void setAliases(String aliases) {
        if (editable()) {
            draft.setAliases(aliases);
            publish();
        }
    }

    public void setDescription(String description) {
        if (editable()) {
            draft.setDescription(description);
            publish();
        }
    }

    public void setInstructions(String instructions) {
        if (editable()) {
            draft.setInstructions(instructions);
            publish();
        }
    }

    public void setTips(String tips) {
        if (editable()) {
            draft.setTips(tips);
            publish();
        }
    }

    public void setCommonMistakes(String commonMistakes) {
        if (editable()) {
            draft.setCommonMistakes(commonMistakes);
            publish();
        }
    }

    public void setNotes(String notes) {
        if (editable()) {
            draft.setNotes(notes);
            publish();
        }
    }

    public void setTrackingType(TrackingType trackingType) {
        if (editable()) {
            draft.setTrackingType(trackingType);
            publish();
        }
    }

    public void setLoadBasis(LoadBasis loadBasis) {
        if (editable()) {
            draft.setLoadBasis(loadBasis);
            publish();
        }
    }

    public void setImplementCount(int count) {
        if (editable()) {
            draft.setImplementCount(count);
            publish();
        }
    }

    public void setLaterality(Laterality laterality) {
        if (editable()) {
            draft.setLaterality(laterality);
            publish();
        }
    }

    public void setPrimaryMuscles(List<String> ids) {
        if (editable()) {
            draft.setPrimaryMuscles(ids);
            publish();
        }
    }

    public void setSecondaryMuscles(List<String> ids) {
        if (editable()) {
            draft.setSecondaryMuscles(ids);
            publish();
        }
    }

    public void setEquipment(List<String> ids) {
        if (editable()) {
            draft.setEquipment(ids);
            publish();
        }
    }

    public void save() {
        if (!editable()) {
            return;
        }
        List<CustomExerciseDraft.Error> errors = draft.validate();
        if (!errors.isEmpty()) {
            showErrors = true;
            publish();
            return;
        }
        status = Status.SAVING;
        showErrors = false;
        publish();
        exercises.save(draft, savedId -> {
            draft.markSaved();
            status = Status.READY;
            publish();
            events.setValue(new Event<>(EditorEvent.SAVED));
        }, error -> {
            status = Status.READY;
            publish();
            events.setValue(new Event<>(EditorEvent.SAVE_FAILED));
        });
    }

    private boolean editable() {
        return draft != null && status == Status.READY;
    }

    private void publish() {
        if (draft == null) {
            state.setValue(new ExerciseEditorState(
                    false, status, "", null, null, null, null, null, null,
                    TrackingType.WEIGHT_REPS, LoadBasis.TOTAL, 1, Laterality.BILATERAL,
                    true, Collections.emptyList(), Collections.emptyList(),
                    Collections.emptyList(), Collections.emptyList()));
            return;
        }
        List<CustomExerciseDraft.Error> errors = showErrors
                ? draft.validate()
                : Collections.emptyList();
        state.setValue(new ExerciseEditorState(
                draft.isNew(),
                status,
                draft.name(),
                draft.aliases(),
                draft.description(),
                draft.instructions(),
                draft.tips(),
                draft.commonMistakes(),
                draft.notes(),
                draft.trackingType(),
                draft.effectiveLoadBasis(),
                draft.effectiveImplementCount(),
                draft.laterality(),
                draft.supportsLoadBasis(),
                draft.primaryMuscleIds(),
                draft.secondaryMuscleIds(),
                draft.equipmentIds(),
                errors));
    }
}
