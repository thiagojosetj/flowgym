package io.github.thiagojosetj.gym.ui.routine;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import java.time.LocalDate;
import java.util.UUID;

import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.domain.routine.*;

public final class RoutineViewModel extends ViewModel {
    private final RoutineRepository repository;
    public RoutineViewModel(RoutineRepository repository) { this.repository = repository; }
    public LiveData<RoutineRepository.Snapshot> snapshot() { return repository.observe(); }
    static String id() { return UUID.randomUUID().toString(); }
    public NextWorkoutSummary next(RoutineRepository.Snapshot s, LocalDate today) {
        return RoutineEngine.nextWorkout(s.routine(), s.adjustments(), s.sessions(), today);
    }
    public SchedulePreview preview(RoutineRepository.Snapshot s, RoutineAdjustment a, LocalDate today) {
        return RoutineEngine.previewAdjustment(s.routine(), s.adjustments(), a, s.sessions(),
                today, today, today.plusDays(6));
    }
    public void save(Routine r, WeeklyGoal g, RoutineReminderConfig c, Runnable done,
                     java.util.function.Consumer<Throwable> error) {
        repository.save(r, g, c, done, error);
    }
    public void adjust(String id, RoutineAdjustment a, Runnable done,
                       java.util.function.Consumer<Throwable> error) {
        repository.adjust(id, a, done, error);
    }
    public void deactivate(String id, Runnable done, java.util.function.Consumer<Throwable> error) {
        repository.deactivate(id, done, error);
    }
    public void start(String id, LocalDate date, String template,
                      java.util.function.Consumer<String> done,
                      java.util.function.Consumer<Throwable> error) {
        repository.start(id, date, template, done, error);
    }
}
