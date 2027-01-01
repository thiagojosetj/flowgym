package io.github.thiagojosetj.gym.ui.routine;

import android.view.View;
import androidx.fragment.app.Fragment;
import com.google.android.material.snackbar.Snackbar;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.databinding.FragmentHomeBinding;
import io.github.thiagojosetj.gym.domain.routine.*;
import io.github.thiagojosetj.gym.ui.common.SafeNavigation;
import io.github.thiagojosetj.gym.ui.common.Today;
import io.github.thiagojosetj.gym.ui.session.ActiveSessionFragment;

public final class RoutineHome {
    private RoutineHome() {}
    static String date(Fragment fragment, LocalDate date) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(fragment.getResources().getConfiguration().getLocales().get(0)).format(date);
    }

    static boolean available(RoutineRepository.Snapshot snapshot, PlannedDay day) {
        return day != null && day.templateId() != null && snapshot.templates().stream()
                .anyMatch(choice -> choice.id().equals(day.templateId()));
    }
    public static void bind(Fragment fragment, FragmentHomeBinding binding, AppContainer app) {
        binding.openRoutine.setOnClickListener(v ->
                SafeNavigation.navigate(fragment, R.id.action_home_to_routine));
        Boolean[] active = {null};
        app.activeSessions.observeActiveHeader().observe(fragment.getViewLifecycleOwner(), session -> {
            active[0] = session != null;
            binding.homeStartRoutine.setEnabled(!active[0]);
        });
        androidx.lifecycle.LiveData<RoutineRepository.Snapshot> current = app.routines.observe();
        boolean[] received = {false};
        Runnable render = () -> {
            RoutineRepository.Snapshot snapshot = current.getValue();
            binding.homeStartRoutine.setVisibility(View.GONE);
            if (snapshot == null) {
                binding.homeNextRoutine.setText(received[0] ? R.string.routine_read_failed
                        : R.string.routine_read_loading);
                return;
            }
            boolean exists = snapshot.routine() != null;
            binding.homeNextRoutine.setText(R.string.home_next_workout_empty);
            if (!exists) return;
            LocalDate today = Today.of(app.clock, app.currentZone());
            NextWorkoutSummary next = RoutineEngine.nextWorkout(snapshot.routine(),
                    snapshot.adjustments(), snapshot.sessions(), today);
            PlannedDay workout = next.nextWorkout();
            binding.homeNextRoutine.setText(workout == null ? fragment.getString(R.string.rt_no_next)
                    : fragment.getString(R.string.home_planned_workout, name(fragment, snapshot, workout), date(fragment, workout.date())));
            boolean canStart = available(snapshot, workout) && workout.date().equals(today)
                    && workout.status() == PlannedDay.DayStatus.PENDING;
            binding.homeStartRoutine.setVisibility(canStart ? View.VISIBLE : View.GONE);
            binding.homeStartRoutine.setEnabled(Boolean.FALSE.equals(active[0]));
            if (canStart) binding.homeStartRoutine.setOnClickListener(v ->
                    start(fragment, app, snapshot, workout, R.id.action_home_to_session));
        };
        current.observe(fragment.getViewLifecycleOwner(), ignored -> {
            received[0] = true;
            render.run();
        });
        RoutineDates.refreshWhileVisible(fragment, render);
    }

    static String name(Fragment fragment, RoutineRepository.Snapshot snapshot, PlannedDay day) {
        if (day.templateId() == null) return day.label() == null ? fragment.getString(R.string.rt_rest) : day.label();
        for (RoutineRepository.Choice choice : snapshot.templates()) {
            if (choice.id().equals(day.templateId())) return choice.name();
        }
        return fragment.getString(R.string.rt_unavailable);
    }

    public static void start(Fragment fragment, AppContainer app, RoutineRepository.Snapshot snapshot,
                             PlannedDay day, int action) {
        app.routines.start(snapshot.routine().id(), day.date(), day.templateId(), id -> {
            if (fragment.isAdded() && fragment.getView() != null) {
                SafeNavigation.navigate(fragment, action, ActiveSessionFragment.args(id));
            }
        }, error -> {
            if (fragment.getView() != null) Snackbar.make(fragment.requireView(),
                    startError(error), Snackbar.LENGTH_LONG).show();
        });
    }

    static int startError(Throwable error) {
        return error instanceof ActiveSessionRepository.UpdateInProgressException
                ? R.string.update_wait_to_start : R.string.rt_start_error;
    }
}
