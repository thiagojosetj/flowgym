package io.github.thiagojosetj.gym.ui.library;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.ExerciseRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseDetail;

public final class ExerciseDetailViewModel extends ViewModel {

    public enum DeleteOutcome { DELETED, FAILED }

    /** Loading, found or missing, so the screen can tell "not loaded yet" from "does not exist". */
    public record State(boolean loading, ExerciseDetail detail) {
        static State loadingState() {
            return new State(true, null);
        }
    }

    private final ExerciseRepository exercises;
    private final String exerciseId;
    private final MutableLiveData<State> state = new MutableLiveData<>(State.loadingState());
    private final MutableLiveData<Event<DeleteOutcome>> deleteOutcome = new MutableLiveData<>();

    public ExerciseDetailViewModel(ExerciseRepository exercises, String exerciseId) {
        this.exercises = exercises;
        this.exerciseId = exerciseId;
        reload();
    }

    public void reload() {
        exercises.loadDetail(exerciseId,
                detail -> state.setValue(new State(false, detail)),
                error -> state.setValue(new State(false, null)));
    }

    public void delete() {
        exercises.delete(exerciseId,
                deleted -> deleteOutcome.setValue(new Event<>(
                        deleted ? DeleteOutcome.DELETED : DeleteOutcome.FAILED)),
                error -> deleteOutcome.setValue(new Event<>(DeleteOutcome.FAILED)));
    }

    public LiveData<State> state() {
        return state;
    }

    public LiveData<Event<DeleteOutcome>> deleteOutcome() {
        return deleteOutcome;
    }
}
