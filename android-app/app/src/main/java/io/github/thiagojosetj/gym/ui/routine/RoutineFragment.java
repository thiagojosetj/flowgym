package io.github.thiagojosetj.gym.ui.routine;

import androidx.appcompat.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.snackbar.Snackbar;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.databinding.FragmentRoutineBinding;
import io.github.thiagojosetj.gym.domain.routine.*;
import io.github.thiagojosetj.gym.ui.common.SafeNavigation;
import io.github.thiagojosetj.gym.ui.common.Today;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;
import io.github.thiagojosetj.gym.ui.session.ActiveSessionFragment;
import io.github.thiagojosetj.gym.ui.MainActivity;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;

public class RoutineFragment extends Fragment {
    private FragmentRoutineBinding binding;
    private RoutineViewModel model;
    private AppContainer app;
    private RoutineRepository.Snapshot snapshot;
    private boolean snapshotReceived;
    private boolean writing;
    private Boolean activeWorkout;
    private Bundle pendingEditor;
    private AlertDialog editorDialog;
    private EditText editorName;
    private List<Spinner> editorSlots;
    private List<RoutineRepository.Choice> editorChoices;
    private RoutineKind editorKind;

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) pendingEditor = state.getBundle("routineEditor");
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        if (editorDialog != null && editorDialog.isShowing()) {
            Bundle draft = new Bundle();
            draft.putString("kind", editorKind.name());
            draft.putString("name", editorName.getText().toString());
            ArrayList<String> ids = new ArrayList<>();
            for (Spinner slot : editorSlots) {
                int i = slot.getSelectedItemPosition();
                ids.add(i <= 0 ? "" : editorChoices.get(i - 1).id());
            }
            draft.putStringArrayList("slots", ids);
            state.putBundle("routineEditor", draft);
        } else if (pendingEditor != null) state.putBundle("routineEditor", pendingEditor);
    }

    @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup parent,
                                       @Nullable Bundle state) {
        binding = FragmentRoutineBinding.inflate(inflater, parent, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        app = ViewModelFactories.container(this);
        model = new ViewModelProvider(this, ViewModelFactories.of(RoutineViewModel.class,
                () -> new RoutineViewModel(app.routines))).get(RoutineViewModel.class);
        RoutineDates.refreshWhileVisible(this, this::render);
        model.snapshot().observe(getViewLifecycleOwner(), value -> {
            snapshotReceived = true;
            snapshot = value;
            render();
            if (value != null && pendingEditor != null) {
                Bundle draft = pendingEditor;
                pendingEditor = null;
                ArrayList<String> ids = draft.getStringArrayList("slots");
                if (ids != null && !ids.isEmpty()) {
                    editor(RoutineKind.valueOf(draft.getString("kind")), ids.size(), draft);
                }
            }
        });
        app.activeSessions.observeActiveHeader().observe(getViewLifecycleOwner(), session -> {
            activeWorkout = session != null;
            render();
        });
    }

    private LocalDate today() { return Today.of(app.clock, app.currentZone()); }
    private LinearLayout column() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, pad / 2);
        return box;
    }
    private TextView text(LinearLayout box, String value) {
        TextView label = new TextView(requireContext());
        label.setText(value);
        label.setTextSize(16);
        label.setPadding(0, 8, 0, 8);
        box.addView(label);
        return label;
    }
    private void heading(LinearLayout box, String value) {
        TextView label = text(box, value);
        label.setTextSize(22);
        label.setAccessibilityHeading(true);
    }
    private Button button(LinearLayout box, String title, Runnable action) {
        Button b = new MaterialButton(requireContext());
        b.setText(title);
        b.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        b.setOnClickListener(v -> { if (!writing) action.run(); });
        box.addView(b);
        return b;
    }
    private EditText field(LinearLayout box, String hint, String value, int type) {
        TextInputLayout layout = new TextInputLayout(requireContext());
        layout.setHint(hint);
        TextInputEditText e = new TextInputEditText(layout.getContext());
        e.setSingleLine(true);
        e.setInputType(type);
        e.setText(value);
        layout.addView(e);
        box.addView(layout);
        return e;
    }
    private void render() {
        if (binding == null) return;
        LinearLayout box = binding.routineContent;
        box.removeAllViews();
        heading(box, getString(R.string.rt_title));
        if (snapshot == null) {
            text(box, getString(snapshotReceived ? R.string.routine_read_failed
                    : R.string.routine_read_loading));
            return;
        }
        Routine r = snapshot.routine();
        if (r == null) {
            text(box, getString(R.string.rt_intro));
            button(box, getString(R.string.rt_create), this::chooseKind);
            return;
        }
        text(box, getString(R.string.rt_name_kind, r.name(), r.kind() == RoutineKind.WEEKLY
                ? getString(R.string.rt_weekly) : getResources().getQuantityString(
                        R.plurals.rt_cycle_length, r.cycleLength(), r.cycleLength())));
        NextWorkoutSummary next = model.next(snapshot, today());
        PlannedDay workout = next.nextWorkout();
        text(box, workout == null ? getString(R.string.rt_no_next) : getString(R.string.rt_next,
                RoutineHome.name(this, snapshot, workout), RoutineHome.date(this, workout.date())));
        if (workout != null && workout.date().equals(today()) && workout.status() == PlannedDay.DayStatus.PENDING) {
            Button start = button(box, getString(R.string.rt_start), () -> RoutineHome.start(this, app, snapshot, workout, R.id.action_routine_to_session));
            start.setEnabled(Boolean.FALSE.equals(activeWorkout) && RoutineHome.available(snapshot, workout));
        }
        if (next.canSkip()) button(box, getString(R.string.rt_skip), () -> preview(RoutineAdjustment.skip(RoutineViewModel.id(), today(), app.clock.millis())));
        if (next.canReschedule()) {
            button(box, getString(R.string.rt_delay), () -> shift(next.shiftDate(), false, 1));
            if (next.canAdvance()) button(box, getString(R.string.rt_advance), () -> shift(next.shiftDate(), true, next.daysUntilNextWorkoutFromShiftDate()));
        }
        if (next.todayPlan().isWorkoutDay() && next.todayPlan().status() == PlannedDay.DayStatus.PENDING) {
            button(box, getString(R.string.rt_sub_today), () -> chooseTemplate(false));
        }
        Button extra = button(box, getString(R.string.rt_extra), () -> chooseTemplate(true));
        extra.setEnabled(Boolean.FALSE.equals(activeWorkout) && !snapshot.templates().isEmpty());
        List<LocalDate> dates = new ArrayList<>();
        for (RoutineSession session : snapshot.sessions()) dates.add(session.localDate());
        DayOfWeek first = WeekFields.of(getResources().getConfiguration().getLocales().get(0)).getFirstDayOfWeek();
        ConsistencyMetrics consistency = ConsistencyMetrics.of(dates, today(), first);
        AdherenceMetrics adherence = AdherenceMetrics.of(r, snapshot.adjustments(), snapshot.sessions(), today());
        heading(box, getString(R.string.rt_consistency_title));
        text(box, getString(R.string.rt_consistency, consistency.sessionsInCurrentWeek(),
                consistency.currentDayStreak()));
        WeeklyGoal goal = snapshot.goal();
        if (goal != null) {
            WeeklyGoalProgress p = WeeklyGoalProgress.evaluate(goal, dates, today(), first);
            text(box, getString(R.string.rt_goal_progress, p.sessionsInCurrentWeek(),
                    p.targetSessionsPerWeek(), p.currentWeekStreak()));
        }
        heading(box, getString(R.string.rt_adherence_title));
        text(box, getString(R.string.rt_adherence, adherence.currentStreakDays(),
                adherence.completedWorkouts(), adherence.honoredRestDays(), adherence.skippedWorkouts(),
                adherence.adherencePercent() == null ? getString(R.string.rt_no_decided)
                        : getString(R.string.rt_percent, adherence.adherencePercent())));
        heading(box, getString(R.string.rt_settings));
        button(box, getString(R.string.rt_settings_title), this::configure);
        if (snapshot.reminder() != null && snapshot.reminder().enabled()
                && !RoutineReminderScheduler.notificationsAllowed(requireContext())) {
            text(box, getString(R.string.rt_notifications_blocked));
            button(box, getString(R.string.rt_allow_notifications), () -> ((MainActivity) requireActivity()).requestRoutineNotifications());
        }
        button(box, getString(R.string.rt_deactivate), () -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.rt_deactivate_title))
                .setMessage(getString(R.string.rt_deactivate_message))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(getString(R.string.rt_deactivate_confirm), (d, w) -> {
                    if (hasCurrentRoutine(r.id())) write((done, error) -> model.deactivate(r.id(), done, error));
                })
                .show());
        text(box, getString(R.string.rt_replace_note));
        button(box, getString(R.string.rt_create_new), this::chooseKind);
    }

    private void chooseKind() {
        new MaterialAlertDialogBuilder(requireContext()).setTitle(getString(R.string.rt_kind_title))
                .setItems(new String[]{getString(R.string.rt_weekly_fixed), getString(R.string.rt_cycle_kind)}, (d, index) -> {
                    if (!hasSnapshot()) return;
                    if (index == 0) editor(RoutineKind.WEEKLY, 7);
                    else {
                        LinearLayout box = column();
                        EditText length = field(box, getString(R.string.rt_cycle_hint), getString(R.string.rt_default_days), 2);
                        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext()).setTitle(getString(R.string.rt_cycle_title))
                                .setView(box).setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(getString(R.string.rt_continue), null).create();
                        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                            if (snapshot == null) {
                                length.setError(getString(R.string.routine_read_failed));
                                return;
                            }
                            int n = integer(length);
                            if (n < 1 || n > RoutineRules.MAX_CYCLE_DAYS) { length.setError(getString(R.string.rt_range_days)); return; }
                            dialog.dismiss();
                            editor(RoutineKind.CYCLE, n);
                        }));
                        dialog.show();
                    }
                }).show();
    }

    private void editor(RoutineKind kind, int count) {
        editor(kind, count, null);
    }

    private void editor(RoutineKind kind, int count, @Nullable Bundle draft) {
        if (snapshot.templates().isEmpty()) {
            message(getString(R.string.rt_no_templates));
            return;
        }
        LinearLayout box = column();
        EditText name = field(box, getString(R.string.rt_name_hint), draft == null ? "" : draft.getString("name", ""), 1);
        name.setId(R.id.routine_editor_name);
        List<RoutineRepository.Choice> templates = new ArrayList<>(snapshot.templates());
        if (draft != null && draft.getStringArrayList("slots") != null) {
            for (String id : draft.getStringArrayList("slots")) {
                if (!id.isEmpty() && templates.stream().noneMatch(c -> c.id().equals(id))) {
                    templates.add(new RoutineRepository.Choice(id, getString(R.string.rt_unavailable)));
                }
            }
        }
        List<String> choices = new ArrayList<>();
        choices.add(getString(R.string.rt_rest));
        for (RoutineRepository.Choice c : templates) choices.add(c.name());
        List<Spinner> slots = new ArrayList<>();
        String[] weekdays = new String[7];
        for (int i = 0; i < 7; i++) weekdays[i] = DayOfWeek.of(i + 1).getDisplayName(
                java.time.format.TextStyle.FULL, getResources().getConfiguration().getLocales().get(0));
        for (int i = 0; i < count; i++) {
            String slotLabel = kind == RoutineKind.WEEKLY ? weekdays[i] : getString(R.string.rt_day, i + 1);
            text(box, slotLabel);
            Spinner spinner = new Spinner(requireContext());
            if (i == 0) spinner.setId(R.id.routine_first_slot);
            spinner.setContentDescription(slotLabel);
            spinner.setMinimumHeight(Math.round(48 * getResources().getDisplayMetrics().density));
            spinner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, choices));
            if (draft != null && draft.getStringArrayList("slots") != null) {
                String id = draft.getStringArrayList("slots").get(i);
                for (int j = 0; j < templates.size(); j++) {
                    if (templates.get(j).id().equals(id)) spinner.setSelection(j + 1);
                }
            }
            box.addView(spinner);
            slots.add(spinner);
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(requireContext());
        scroll.addView(box);
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext()).setTitle(getString(R.string.rt_editor_title))
                .setView(scroll).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(getString(R.string.rt_save), null).create();
        editorDialog = dialog;
        editorName = name;
        editorSlots = slots;
        editorChoices = templates;
        editorKind = kind;
        dialog.setOnDismissListener(ignored -> { if (editorDialog == dialog) editorDialog = null; });
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            // Room can invalidate the plan while this dialog is open. Keep the draft.
            if (snapshot == null) {
                name.setError(getString(R.string.routine_read_failed));
                return;
            }
            name.setError(null);
            List<RoutineSlot> values = new ArrayList<>();
            for (int i = 0; i < slots.size(); i++) {
                int selected = slots.get(i).getSelectedItemPosition();
                if (selected > 0 && snapshot.templates().stream().noneMatch(
                        c -> c.id().equals(templates.get(selected - 1).id()))) {
                    message(getString(R.string.rt_no_templates));
                    return;
                }
                values.add(selected == 0 ? RoutineSlot.rest(i, getString(R.string.rt_rest))
                        : RoutineSlot.workout(i, templates.get(selected - 1).id(), choices.get(selected)));
            }
            try {
                Routine r = new Routine(RoutineViewModel.id(), name.getText().toString(), kind, today(), values);
                RoutineReminderConfig reminder = snapshot.reminder();
                if (reminder == null) reminder = new RoutineReminderConfig(false, LocalTime.of(9, 0), 0);
                RoutineReminderConfig finalReminder = reminder;
                dialog.dismiss();
                write((done, error) -> model.save(r, null, finalReminder, done, error));
            } catch (IllegalArgumentException e) {
                message(getString(R.string.rt_invalid_routine));
            }
        }));
        dialog.show();
    }

    private void configure() {
        LinearLayout box = column();
        WeeklyGoal old = snapshot.goal();
        RoutineReminderConfig reminder = snapshot.reminder();
        EditText goal = field(box, getString(R.string.rt_goal_hint), old == null ? "" : String.valueOf(old.targetSessionsPerWeek()), 2);
        CheckBox enabled = new MaterialCheckBox(requireContext());
        enabled.setId(R.id.routine_reminder_enabled);
        enabled.setText(getString(R.string.rt_reminder_enable));
        enabled.setChecked(reminder != null && reminder.enabled());
        box.addView(enabled);
        EditText time = field(box, getString(R.string.rt_time_hint), reminder == null ? getString(R.string.rt_default_time) : reminder.reminderTime().toString(), 1);
        EditText lead = field(box, getString(R.string.rt_lead_hint), reminder == null ? getString(R.string.rt_default_lead) : String.valueOf(reminder.leadMinutes()), 2);
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext()).setTitle(getString(R.string.rt_settings_title))
                .setView(box).setNegativeButton(android.R.string.cancel, null).setPositiveButton(getString(R.string.rt_save), null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                if (snapshot == null) {
                    goal.setError(getString(R.string.routine_read_failed));
                    return;
                }
                goal.setError(null);
                boolean noChange = goal.getText().toString().isEmpty()
                        || (old != null && old.targetSessionsPerWeek() == integer(goal));
                WeeklyGoal g = noChange ? null : new WeeklyGoal(RoutineViewModel.id(), integer(goal), today(), null);
                RoutineReminderConfig c = new RoutineReminderConfig(enabled.isChecked(),
                        LocalTime.parse(time.getText().toString()), integer(lead));
                dialog.dismiss();
                write((done, error) -> app.routines.configure(g, c, done, error));
            } catch (IllegalArgumentException | DateTimeParseException e) {
                message(getString(R.string.rt_invalid_settings));
            }
        }));
        dialog.show();
    }

    private int integer(EditText field) {
        try { return Integer.parseInt(field.getText().toString()); }
        catch (NumberFormatException e) { return -1; }
    }
    private void shift(LocalDate date, boolean advance, int initial) {
        if (snapshot == null || snapshot.routine() == null) {
            message(getString(R.string.rt_stale));
            return;
        }
        LocalDate chosenToday = today();
        String routineId = snapshot.routine().id();
        LinearLayout box = column();
        EditText days = field(box, getString(R.string.rt_shift_hint), String.valueOf(initial), 2);
        new MaterialAlertDialogBuilder(requireContext()).setTitle(advance ? getString(R.string.rt_advance) : getString(R.string.rt_delay_title))
                .setView(box).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(getString(R.string.rt_preview), (d, w) -> {
                    if (!chosenToday.equals(today()) || snapshot == null || snapshot.routine() == null
                            || !routineId.equals(snapshot.routine().id())) {
                        message(getString(R.string.rt_stale));
                        return;
                    }
                    int n = integer(days);
                    if (n < 1 || n > RoutineRules.MAX_SHIFT_DAYS) { message(getString(R.string.rt_range_days_message)); return; }
                    preview(RoutineAdjustment.shift(RoutineViewModel.id(), date, advance ? -n : n, app.clock.millis()));
                }).show();
    }
    private boolean hasSnapshot() {
        if (snapshot != null) return true;
        message(getString(R.string.routine_read_failed));
        return false;
    }

    private boolean hasCurrentRoutine(String id) {
        if (!hasSnapshot()) return false;
        if (snapshot.routine() != null && id.equals(snapshot.routine().id())) return true;
        message(getString(R.string.rt_stale));
        return false;
    }

    private void chooseTemplate(boolean extra) {
        LocalDate chosenDate = today();
        String routineId = snapshot.routine().id();
        PlannedDay planned = model.next(snapshot, chosenDate).todayPlan();
        List<RoutineRepository.Choice> choices = new ArrayList<>();
        for (RoutineRepository.Choice choice : snapshot.templates()) {
            if (!choice.id().equals(planned.templateId())) choices.add(choice);
        }
        if (choices.isEmpty()) { message(getString(R.string.rt_no_other)); return; }
        String[] names = new String[choices.size()];
        for (int i = 0; i < names.length; i++) names[i] = choices.get(i).name();
        new MaterialAlertDialogBuilder(requireContext()).setTitle(extra ? getString(R.string.rt_extra) : getString(R.string.rt_substitute))
                .setItems(names, (d, index) -> {
                    if (!hasCurrentRoutine(routineId)) return;
                    if (!today().equals(chosenDate)) {
                        message(getString(R.string.rt_stale));
                        return;
                    }
                    String id = choices.get(index).id();
                    if (extra) {
                        new MaterialAlertDialogBuilder(requireContext()).setTitle(getString(R.string.rt_extra_title))
                                .setMessage(getString(R.string.rt_extra_message))
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(getString(R.string.rt_start_confirm), (a, b) -> {
                                    if (!hasCurrentRoutine(routineId)) return;
                                    if (!today().equals(chosenDate)) {
                                        message(getString(R.string.rt_stale));
                                        return;
                                    }
                                    app.routines.startExtra(routineId, chosenDate, id,
                                            this::navigate, error -> {
                                                if (isAdded() && getView() != null) {
                                                    message(getString(RoutineHome.startError(error)));
                                                }
                                            });
                                }).show();
                    } else preview(RoutineAdjustment.substitute(RoutineViewModel.id(), today(), id, null, app.clock.millis()));
                }).show();
    }
    private void navigate(String session) {
        if (isAdded() && getView() != null) SafeNavigation.navigate(this, R.id.action_routine_to_session, ActiveSessionFragment.args(session));
    }
    private void preview(RoutineAdjustment adjustment) {
        RoutineRepository.Snapshot before = snapshot;
        try {
            SchedulePreview preview = model.preview(before, adjustment, today());
            if (!preview.hasChanges()) { message(getString(R.string.rt_no_change)); return; }
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < preview.before().size(); i++) {
                PlannedDay a = preview.before().get(i), b = preview.after().get(i);
                text.append(RoutineHome.date(this, a.date())).append(" · ").append(previewDay(before, a))
                        .append(" → ").append(previewDay(before, b)).append("\n");
            }
            new MaterialAlertDialogBuilder(requireContext()).setTitle(getString(R.string.rt_preview_title))
                    .setMessage(text.toString()).setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(getString(R.string.rt_confirm), (d, w) -> {
                        if (snapshot != before) { message(getString(R.string.rt_stale)); return; }
                        write((done, error) -> model.adjust(before.routine().id(), adjustment, done, error));
                    }).show();
        } catch (IllegalArgumentException e) { message(getString(R.string.rt_invalid_adjust)); }
    }
    private String previewDay(RoutineRepository.Snapshot state, PlannedDay day) {
        String name = RoutineHome.name(this, state, day);
        return day.status() == PlannedDay.DayStatus.SKIPPED ? getString(R.string.rt_skipped, name) : name;
    }
    private interface Write { void run(Runnable done, java.util.function.Consumer<Throwable> error); }
    private void write(Write operation) {
        if (writing) return;
        writing = true;
        operation.run(() -> { writing = false; }, error -> { writing = false; message(getString(R.string.rt_save_error)); });
    }
    private void message(String message) {
        if (getView() != null) Snackbar.make(requireView(), message, Snackbar.LENGTH_LONG).show();
    }
    @Override public void onDestroyView() {
        if (editorDialog != null) editorDialog.dismiss();
        super.onDestroyView();
        binding = null;
    }
}
