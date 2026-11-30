package io.github.thiagojosetj.gym.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.databinding.DialogWeeklyGoalBinding;
import io.github.thiagojosetj.gym.databinding.FragmentHomeBinding;
import io.github.thiagojosetj.gym.domain.routine.AdherenceMetrics;
import io.github.thiagojosetj.gym.domain.routine.ConsistencyMetrics;
import io.github.thiagojosetj.gym.domain.routine.NextWorkoutSummary;
import io.github.thiagojosetj.gym.domain.routine.PlannedDay;
import io.github.thiagojosetj.gym.domain.routine.Routine;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineRules;
import io.github.thiagojosetj.gym.domain.routine.WeeklyGoalProgress;
import io.github.thiagojosetj.gym.domain.template.TemplateSummary;
import io.github.thiagojosetj.gym.ui.TabNavigator;
import io.github.thiagojosetj.gym.ui.common.SafeNavigation;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;
import io.github.thiagojosetj.gym.ui.routines.SchedulePreviewFormatter;
import io.github.thiagojosetj.gym.ui.session.ActiveSessionFragment;
import io.github.thiagojosetj.gym.ui.templates.editor.TemplateEditorFragment;

/** Start screen: next workout, consistency vs adherence metrics, weekly goals, and shortcuts. */
public class HomeFragment extends Fragment {

    private static final int[] RESCHEDULE_OPTIONS = {1, 2, 3, 7};

    private FragmentHomeBinding binding;
    private HomeViewModel viewModel;
    private List<TemplateSummary> availableTemplates = Collections.emptyList();
    @Nullable
    private AlertDialog openDialog;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this,
                ViewModelFactories.of(HomeViewModel.class,
                        () -> new HomeViewModel(app.templates, app.activeSessions,
                                app.routines, app.goals, app.clock, app.zone)))
                .get(HomeViewModel.class);

        viewModel.templateCount().observe(getViewLifecycleOwner(), count -> {
            int value = count == null ? 0 : count;
            binding.templatesCount.setText(value == 0
                    ? getString(R.string.home_templates_empty)
                    : getResources().getQuantityString(R.plurals.home_templates_count, value, value));
        });

        viewModel.templates().observe(getViewLifecycleOwner(),
                list -> availableTemplates = list == null ? Collections.emptyList() : list);

        viewModel.activeSession().observe(getViewLifecycleOwner(), session -> {
            binding.sessionBanner.setVisibility(session == null ? View.GONE : View.VISIBLE);
            if (session != null) {
                binding.bannerName.setText(session.name());
                binding.bannerAction.setOnClickListener(v -> SafeNavigation.navigate(this,
                        R.id.action_home_to_session, ActiveSessionFragment.args(session.id())));
            }
        });

        viewModel.dashboard().observe(getViewLifecycleOwner(), this::renderDashboard);

        viewModel.openedSession().observe(getViewLifecycleOwner(), event -> {
            String sessionId = event.consume();
            if (sessionId != null) {
                SafeNavigation.navigate(this, R.id.action_home_to_session,
                        ActiveSessionFragment.args(sessionId));
            }
        });

        viewModel.previewEvent().observe(getViewLifecycleOwner(), event -> {
            HomeViewModel.PendingPreview preview = event.consume();
            if (preview != null) {
                showPreviewDialog(preview);
            }
        });

        viewModel.message().observe(getViewLifecycleOwner(), event -> {
            Integer msg = event.consume();
            if (msg != null && binding != null) {
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_LONG).show();
            }
        });

        binding.buttonManageRoutines.setOnClickListener(v ->
                SafeNavigation.navigate(this, R.id.action_home_to_routines));
        binding.buttonTemplates.setOnClickListener(v -> tabs().selectTab(R.id.templateListFragment));
        binding.buttonLibrary.setOnClickListener(v -> tabs().selectTab(R.id.exerciseLibraryFragment));
        binding.buttonCreateTemplate.setOnClickListener(v ->
                SafeNavigation.navigate(this, R.id.action_home_to_editor,
                        TemplateEditorFragment.args(null)));

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_home, menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.action_settings) {
                    SafeNavigation.navigate(HomeFragment.this, R.id.action_home_to_settings);
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    private void renderDashboard(@Nullable RoutineRepository.HomeDashboard dash) {
        if (dash == null || binding == null) {
            return;
        }
        renderNextWorkoutCard(dash);
        renderMetricsCard(dash);
        renderGoalCard(dash);
    }

    private void renderNextWorkoutCard(RoutineRepository.HomeDashboard dash) {
        RoutineRepository.SavedRoutine saved = dash.activeRoutine();
        NextWorkoutSummary summary = dash.nextWorkout();
        if (saved == null || summary == null) {
            binding.nextWorkoutEmpty.setVisibility(View.VISIBLE);
            binding.nextWorkoutContent.setVisibility(View.GONE);
            binding.buttonManageRoutines.setText(R.string.home_routine_setup);
            return;
        }

        Routine routine = saved.routine();
        Map<String, String> names = dash.templateNames();
        Locale locale = locale();

        binding.nextWorkoutEmpty.setVisibility(View.GONE);
        binding.nextWorkoutContent.setVisibility(View.VISIBLE);
        binding.buttonManageRoutines.setText(R.string.home_routine_manage);

        String kindText = routine.kind() == RoutineKind.WEEKLY
                ? getString(R.string.home_routine_kind_weekly)
                : getString(R.string.home_routine_kind_cycle, routine.cycleLength());
        binding.nextWorkoutRoutineMeta.setText(
                getString(R.string.home_routine_meta, routine.name(), kindText));

        PlannedDay todayPlan = summary.todayPlan();
        binding.nextWorkoutToday.setText(todayHeadline(routine, todayPlan, names, locale));

        PlannedDay next = summary.nextWorkout();
        if (next != null) {
            String nextName = SchedulePreviewFormatter.plannedWorkoutName(
                    getResources(), next, names);
            int daysUntil = summary.daysUntilNextWorkout();
            binding.nextWorkoutUpcoming.setVisibility(View.VISIBLE);
            binding.nextWorkoutUpcoming.setText(daysUntil <= 0
                    ? getString(R.string.home_routine_next_today, nextName)
                    : getResources().getQuantityString(
                            R.plurals.home_routine_next_in_days, daysUntil, daysUntil, nextName));
        } else {
            binding.nextWorkoutUpcoming.setVisibility(View.GONE);
        }

        boolean canStartPlanned = todayPlan.isWorkoutDay()
                && todayPlan.status() == PlannedDay.DayStatus.PENDING
                && todayPlan.templateId() != null;
        binding.buttonStartPlanned.setVisibility(canStartPlanned ? View.VISIBLE : View.GONE);
        if (canStartPlanned) {
            String todayName = SchedulePreviewFormatter.plannedWorkoutName(
                    getResources(), todayPlan, names);
            binding.buttonStartPlanned.setText(
                    getString(R.string.home_routine_action_start, todayName));
            binding.buttonStartPlanned.setOnClickListener(v -> viewModel.startPlanned(
                    routine.id(), dash.today(), todayPlan.templateId()));
        }

        boolean showAdvance = summary.canAdvance() && next != null && next.templateId() != null;
        boolean showReschedule = summary.canReschedule();
        binding.routineShiftRow.setVisibility(
                (showAdvance || showReschedule) ? View.VISIBLE : View.GONE);
        binding.buttonAdvance.setVisibility(showAdvance ? View.VISIBLE : View.GONE);
        if (showAdvance) {
            binding.buttonAdvance.setOnClickListener(v -> viewModel.requestAdvancePreview(
                    routine.id(), dash.today(), summary.daysUntilNextWorkout(),
                    next.templateId()));
        }
        binding.buttonReschedule.setVisibility(showReschedule ? View.VISIBLE : View.GONE);
        if (showReschedule) {
            binding.buttonReschedule.setOnClickListener(v ->
                    showReschedulePicker(routine.id(), dash.today()));
        }

        binding.buttonSkip.setVisibility(summary.canSkip() ? View.VISIBLE : View.GONE);
        if (summary.canSkip()) {
            binding.buttonSkip.setOnClickListener(v ->
                    viewModel.requestSkipPreview(routine.id(), dash.today()));
        }

        binding.buttonDifferentWorkout.setOnClickListener(v -> showDifferentWorkoutPicker(dash));
    }

    private String todayHeadline(Routine routine, PlannedDay todayPlan,
                                 Map<String, String> names, Locale locale) {
        if (todayPlan.kind() == PlannedDay.DayKind.BEFORE_ROUTINE) {
            return getString(R.string.home_routine_starts_on,
                    SchedulePreviewFormatter.mediumDate(routine.anchorDate(), locale),
                    routine.name());
        }
        if (todayPlan.kind() == PlannedDay.DayKind.RESCHEDULED_REST) {
            return getString(R.string.home_routine_today_rescheduled);
        }
        if (!todayPlan.isWorkoutDay()) {
            return getString(R.string.home_routine_today_rest);
        }
        String workoutName = SchedulePreviewFormatter.plannedWorkoutName(
                getResources(), todayPlan, names);
        return switch (todayPlan.status()) {
            case COMPLETED -> getString(R.string.home_routine_today_completed, workoutName);
            case SKIPPED -> getString(R.string.home_routine_today_skipped, workoutName);
            default -> getString(R.string.home_routine_today_workout, workoutName);
        };
    }

    private void renderMetricsCard(RoutineRepository.HomeDashboard dash) {
        ConsistencyMetrics c = dash.consistency();
        if (c.totalSessions() == 0) {
            binding.consistencyBody.setText(R.string.home_consistency_empty);
        } else {
            String current = plural(R.plurals.home_days_count, c.currentDayStreak());
            String longest = plural(R.plurals.home_days_count, c.longestDayStreak());
            String week = plural(R.plurals.home_sessions_count, c.sessionsInCurrentWeek());
            binding.consistencyBody.setText(getString(
                    R.string.home_consistency_summary, current, longest, week));
        }

        if (dash.activeRoutine() == null) {
            binding.adherenceSection.setVisibility(View.GONE);
            return;
        }
        binding.adherenceSection.setVisibility(View.VISIBLE);
        AdherenceMetrics a = dash.adherence();
        if (a.adherencePercent() == null || a.workoutAdherencePercent() == null) {
            // Honest zero-decided-days state: never invent 0% or 100% (PRODUCT_SPEC §12.3).
            binding.adherenceBody.setText(R.string.home_adherence_undecided);
            binding.adherenceDetail.setVisibility(View.GONE);
            return;
        }

        String streak = plural(R.plurals.home_days_count, a.currentStreakDays());
        binding.adherenceBody.setText(getString(R.string.home_adherence_summary,
                a.adherencePercent(), a.workoutAdherencePercent(), streak));

        String breakdown = getString(R.string.home_adherence_breakdown,
                a.completedWorkouts(), a.honoredRestDays(),
                a.skippedWorkouts(), a.missedWorkouts());
        List<String> notes = new ArrayList<>();
        notes.add(breakdown);
        if (a.extraSessions() > 0) {
            notes.add(plural(R.plurals.home_adherence_extras, a.extraSessions()));
        }
        if (a.rescheduledDays() > 0) {
            notes.add(plural(R.plurals.home_adherence_rescheduled, a.rescheduledDays()));
        }
        binding.adherenceDetail.setVisibility(View.VISIBLE);
        if (notes.size() == 1) {
            binding.adherenceDetail.setText(breakdown);
        } else {
            String tail = notes.size() == 2
                    ? notes.get(1)
                    : getString(R.string.home_adherence_optional_notes, notes.get(1), notes.get(2));
            binding.adherenceDetail.setText(getString(
                    R.string.home_adherence_optional_notes, breakdown, tail));
        }
    }

    private void renderGoalCard(RoutineRepository.HomeDashboard dash) {
        WeeklyGoalProgress progress = dash.goalProgress();
        if (dash.activeGoal() == null || progress == null) {
            binding.goalBody.setText(R.string.home_goal_empty);
            binding.goalStreak.setVisibility(View.GONE);
            binding.buttonClearGoal.setVisibility(View.GONE);
            binding.buttonEditGoal.setText(R.string.home_goal_set);
            binding.buttonEditGoal.setOnClickListener(v -> showGoalDialog(3));
            return;
        }

        String counts = getString(R.string.home_goal_progress,
                progress.sessionsInCurrentWeek(), progress.targetSessionsPerWeek());
        String status = getString(progress.currentWeekMet()
                ? R.string.home_goal_status_met
                : R.string.home_goal_status_in_progress);
        binding.goalBody.setText(getString(R.string.home_adherence_optional_notes, counts, status));

        String currentWeeks = plural(R.plurals.home_weeks_count, progress.currentWeekStreak());
        String longestWeeks = plural(R.plurals.home_weeks_count, progress.longestWeekStreak());
        binding.goalStreak.setVisibility(View.VISIBLE);
        binding.goalStreak.setText(getString(
                R.string.home_goal_streak, currentWeeks, longestWeeks));

        binding.buttonClearGoal.setVisibility(View.VISIBLE);
        binding.buttonClearGoal.setOnClickListener(v -> confirmClearGoal());
        binding.buttonEditGoal.setText(R.string.home_goal_edit);
        binding.buttonEditGoal.setOnClickListener(v ->
                showGoalDialog(progress.targetSessionsPerWeek()));
    }

    private void showReschedulePicker(String routineId, java.time.LocalDate today) {
        dismissDialog();
        String[] labels = new String[RESCHEDULE_OPTIONS.length];
        for (int i = 0; i < RESCHEDULE_OPTIONS.length; i++) {
            labels[i] = plural(R.plurals.home_routine_reschedule_days, RESCHEDULE_OPTIONS[i]);
        }
        openDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.home_routine_reschedule_title)
                .setItems(labels, (dialog, which) -> viewModel.requestReschedulePreview(
                        routineId, today, RESCHEDULE_OPTIONS[which]))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showDifferentWorkoutPicker(RoutineRepository.HomeDashboard dash) {
        if (availableTemplates.isEmpty()) {
            Snackbar.make(binding.getRoot(), R.string.home_routine_no_templates_for_different,
                    Snackbar.LENGTH_LONG).show();
            return;
        }
        dismissDialog();
        String[] labels = new String[availableTemplates.size()];
        for (int i = 0; i < availableTemplates.size(); i++) {
            labels[i] = availableTemplates.get(i).name();
        }
        openDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.home_routine_different_pick_title)
                .setItems(labels, (dialog, which) -> showDifferentModeDialog(
                        dash, availableTemplates.get(which)))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showDifferentModeDialog(RoutineRepository.HomeDashboard dash,
                                         TemplateSummary picked) {
        dismissDialog();
        RoutineRepository.SavedRoutine active = dash.activeRoutine();
        boolean canSubstitute = active != null
                && !dash.today().isBefore(active.routine().anchorDate());
        if (!canSubstitute) {
            viewModel.startExtraWorkout(picked.id());
            return;
        }
        String[] options = {
                getString(R.string.home_routine_different_substitute),
                getString(R.string.home_routine_different_extra)
        };
        openDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.home_routine_different_mode_title, picked.name()))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        viewModel.requestSubstitutePreview(
                                active.routine().id(), dash.today(), picked.id());
                    } else {
                        viewModel.startExtraWorkout(picked.id());
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showPreviewDialog(HomeViewModel.PendingPreview pending) {
        dismissDialog();
        String extraNote = pending.action() == HomeViewModel.PreviewAction.SKIP
                ? getString(R.string.home_routine_preview_skip_note)
                : null;
        String message = SchedulePreviewFormatter.previewMessage(
                getResources(), pending.preview(), pending.templateNames(), locale(), extraNote);
        int confirmText = (pending.action() == HomeViewModel.PreviewAction.ADVANCE
                || pending.action() == HomeViewModel.PreviewAction.SUBSTITUTE)
                ? R.string.home_routine_preview_confirm_start
                : R.string.home_routine_preview_confirm;
        openDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.home_routine_preview_title)
                .setMessage(message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(confirmText,
                        (dialog, which) -> viewModel.confirmPending(pending))
                .show();
    }

    private void showGoalDialog(int currentTarget) {
        dismissDialog();
        DialogWeeklyGoalBinding form = DialogWeeklyGoalBinding.inflate(getLayoutInflater());
        form.goalTargetInput.setText(String.valueOf(currentTarget));
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.home_goal_dialog_title)
                .setView(form.getRoot())
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, null)
                .show();
        openDialog = dialog;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            form.goalTargetLayout.setError(null);
            String raw = form.goalTargetInput.getText() == null
                    ? "" : form.goalTargetInput.getText().toString().trim();
            try {
                int parsed = Integer.parseInt(raw);
                if (parsed < RoutineRules.MIN_WEEKLY_GOAL
                        || parsed > RoutineRules.MAX_WEEKLY_GOAL) {
                    form.goalTargetLayout.setError(getString(R.string.home_goal_error_range));
                    return;
                }
                viewModel.saveWeeklyGoal(parsed);
                dialog.dismiss();
            } catch (NumberFormatException e) {
                form.goalTargetLayout.setError(getString(R.string.home_goal_error_range));
            }
        });
    }

    private void confirmClearGoal() {
        dismissDialog();
        openDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.home_goal_clear_title)
                .setMessage(R.string.home_goal_clear_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.home_goal_clear,
                        (dialog, which) -> viewModel.clearWeeklyGoal())
                .show();
    }

    private String plural(int pluralResId, int count) {
        return getResources().getQuantityString(pluralResId, count, count);
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private TabNavigator tabs() {
        return (TabNavigator) requireActivity();
    }

    private void dismissDialog() {
        if (openDialog != null && openDialog.isShowing()) {
            openDialog.dismiss();
        }
        openDialog = null;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refreshIfDayChanged();
        }
    }

    @Override
    public void onDestroyView() {
        dismissDialog();
        binding = null;
        super.onDestroyView();
    }
}
