package io.github.thiagojosetj.gym.ui.routines;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;

/** ViewModel for the saved-routines management list (ROU-01, ROU-02, ROU-04). */
public final class RoutineListViewModel extends ViewModel {

    private final RoutineRepository routines;
    private final LiveData<List<RoutineRepository.SavedRoutine>> list;
    private final MutableLiveData<Event<Integer>> message = new MutableLiveData<>();
    private boolean actionBusy;

    public RoutineListViewModel(RoutineRepository routines) {
        this.routines = routines;
        this.list = routines.observeRoutines();
    }

    public LiveData<List<RoutineRepository.SavedRoutine>> routines() {
        return list;
    }

    public LiveData<Event<Integer>> message() {
        return message;
    }

    public void setActive(String routineId, boolean active) {
        if (actionBusy) {
            return;
        }
        actionBusy = true;
        if (active) {
            routines.setActive(routineId,
                    () -> actionBusy = false,
                    e -> {
                        actionBusy = false;
                        message.setValue(new Event<>(R.string.routine_error_action_failed));
                    });
        } else {
            routines.deactivateActive(
                    () -> actionBusy = false,
                    e -> {
                        actionBusy = false;
                        message.setValue(new Event<>(R.string.routine_error_action_failed));
                    });
        }
    }

    public void delete(String routineId) {
        if (actionBusy) {
            return;
        }
        actionBusy = true;
        routines.deleteRoutine(routineId,
                ignored -> actionBusy = false,
                e -> {
                    actionBusy = false;
                    message.setValue(new Event<>(R.string.routine_error_action_failed));
                });
    }
}
