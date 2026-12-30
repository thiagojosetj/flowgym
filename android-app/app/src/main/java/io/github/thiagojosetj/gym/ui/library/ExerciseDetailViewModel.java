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
    private long loadGeneration;
    private boolean deleting;
    private boolean deleted;

    public ExerciseDetailViewModel(ExerciseRepository exercises, String exerciseId) {
        this.exercises = exercises;
        this.exerciseId = exerciseId;
        reload();
    }

    public void reload() {
        if (deleting || deleted) {
            return;
        }
        final long generation = ++loadGeneration;
        exercises.loadDetail(exerciseId,
                detail -> {
                    if (generation != loadGeneration || deleted) {
                        return;
                    }
                    state.setValue(new State(false, detail));
                },
                error -> {
                    if (generation != loadGeneration || deleted) {
                        return;
                    }
                    state.setValue(new State(false, null));
                });
    }

    public void delete() {
        if (deleting || deleted) {
            return;
        }
        deleting = true;
        loadGeneration++;
        exercises.delete(exerciseId,
                removed -> {
                    deleting = false;
                    boolean ok = Boolean.TRUE.equals(removed);
                    if (ok) {
                        deleted = true;
                    }
                    deleteOutcome.setValue(new Event<>(
                            ok ? DeleteOutcome.DELETED : DeleteOutcome.FAILED));
                },
                error -> {
                    deleting = false;
                    deleteOutcome.setValue(new Event<>(DeleteOutcome.FAILED));
                });
    }

    public LiveData<State> state() {
        return state;
    }

    public LiveData<Event<DeleteOutcome>> deleteOutcome() {
        return deleteOutcome;
    }
}
