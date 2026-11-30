package io.github.thiagojosetj.gym.ui.routines;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.FragmentRoutineEditorBinding;
import io.github.thiagojosetj.gym.databinding.ItemRoutineSlotBinding;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineRules;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.domain.template.TemplateSummary;
import io.github.thiagojosetj.gym.ui.common.PickedDays;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Create/edit form for fixed weekly (`ROU-01`) and N-day cyclic (`ROU-02`) routines with
 * reminder settings (`ROU-04`).
 */
public class RoutineEditorFragment extends Fragment {

    private static final String ARG_ROUTINE_ID = "routineId";
    private static final String DATE_PICKER_TAG = "routine_anchor_date_picker";
    private static final DateTimeFormatter TIME_INPUT_FORMAT =
            DateTimeFormatter.ofPattern("H:mm", Locale.US);

    private FragmentRoutineEditorBinding binding;
    private RoutineEditorViewModel viewModel;
    private List<TemplateSummary> templates = Collections.emptyList();
    private boolean applyingState;
    private boolean reminderFieldsSeeded;
    private boolean editFieldsSeeded;
    @Nullable
    private AlertDialog openDialog;

    /** Navigation arguments: null = new routine (ADR-0018). */
    public static Bundle args(@Nullable String routineId) {
        Bundle bundle = new Bundle();
        bundle.putString(ARG_ROUTINE_ID, routineId);
        return bundle;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentRoutineEditorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        String routineId = getArguments() == null ? null : getArguments().getString(ARG_ROUTINE_ID);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(
                RoutineEditorViewModel.class,
                () -> new RoutineEditorViewModel(app.routines, app.templates,
                        app.clock, app.zone, routineId)))
                .get(RoutineEditorViewModel.class);

        Fragment openPicker = getChildFragmentManager().findFragmentByTag(DATE_PICKER_TAG);
        if (openPicker instanceof MaterialDatePicker) {
            listenToPicker(asDatePicker(openPicker));
        }

        wireInputs();

        viewModel.templates().observe(getViewLifecycleOwner(), items -> {
            templates = items == null ? Collections.emptyList() : items;
            RoutineEditorViewModel.DraftState cur = viewModel.draft().getValue();
            if (cur != null) {
                render(cur);
            }
        });
        viewModel.draft().observe(getViewLifecycleOwner(), this::render);
        viewModel.saved().observe(getViewLifecycleOwner(), event -> {
            if (Boolean.TRUE.equals(event.consume()) && isAdded()) {
                NavHostFragment.findNavController(this).popBackStack();
            }
        });
        viewModel.error().observe(getViewLifecycleOwner(), event -> {
            Integer msg = event.consume();
            if (msg != null && binding != null) {
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void wireInputs() {
        binding.nameInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!applyingState) {
                    binding.nameLayout.setError(null);
                    viewModel.setName(s == null ? "" : s.toString());
                }
            }
        });

        binding.kindGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (applyingState || !isChecked) {
                return;
            }
            viewModel.setKind(checkedId == R.id.kind_cycle
                    ? RoutineKind.CYCLE
                    : RoutineKind.WEEKLY);
        });

        binding.buttonAnchorDate.setOnClickListener(v -> openAnchorPicker());
        binding.buttonAddDay.setOnClickListener(v -> viewModel.addCycleDay());
        binding.buttonRemoveDay.setOnClickListener(v -> viewModel.removeLastCycleDay());

        binding.switchReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!applyingState) {
                viewModel.setReminderEnabled(isChecked);
            }
        });
        binding.switchActive.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!applyingState) {
                viewModel.setActive(isChecked);
            }
        });
        binding.buttonSaveRoutine.setOnClickListener(v -> attemptSave());
    }

    private void render(RoutineEditorViewModel.DraftState state) {
        applyingState = true;
        updateTitle(state.isEdit());

        String currentName = binding.nameInput.getText() == null
                ? "" : binding.nameInput.getText().toString();
        if (!currentName.equals(state.name()) && !binding.nameInput.hasFocus()) {
            binding.nameInput.setText(state.name());
        }

        binding.kindGroup.check(state.kind() == RoutineKind.CYCLE
                ? R.id.kind_cycle
                : R.id.kind_weekly);

        Locale locale = getResources().getConfiguration().getLocales().get(0);
        binding.buttonAnchorDate.setText(getString(
                R.string.routine_editor_anchor_label,
                SchedulePreviewFormatter.mediumDate(state.anchorDate(), locale)));

        boolean isCycle = state.kind() == RoutineKind.CYCLE;
        binding.cycleControls.setVisibility(isCycle ? View.VISIBLE : View.GONE);
        binding.buttonAddDay.setEnabled(
                isCycle && state.slots().size() < RoutineRules.MAX_CYCLE_DAYS);
        binding.buttonRemoveDay.setEnabled(isCycle && state.slots().size() > 1);
        binding.noTemplatesNotice.setVisibility(templates.isEmpty() ? View.VISIBLE : View.GONE);

        renderSlots(state);

        binding.switchReminder.setChecked(state.reminderEnabled());
        binding.reminderFields.setVisibility(state.reminderEnabled() ? View.VISIBLE : View.GONE);
        boolean shouldSeedEdit = state.isEdit() && !editFieldsSeeded;
        if (!reminderFieldsSeeded || shouldSeedEdit) {
            String timeText = String.format(Locale.US, "%02d:%02d",
                    state.reminderTime().getHour(), state.reminderTime().getMinute());
            if (shouldSeedEdit || isBlank(binding.reminderTimeInput.getText())) {
                binding.reminderTimeInput.setText(timeText);
            }
            if (shouldSeedEdit || isBlank(binding.reminderLeadInput.getText())) {
                binding.reminderLeadInput.setText(String.valueOf(state.reminderLeadMinutes()));
            }
            reminderFieldsSeeded = true;
            if (shouldSeedEdit) {
                editFieldsSeeded = true;
            }
        }

        binding.switchActive.setChecked(state.active());
        applyingState = false;
    }

    private void renderSlots(RoutineEditorViewModel.DraftState state) {
        binding.slotsContainer.removeAllViews();
        Map<String, String> names = new HashMap<>(templates.size());
        for (TemplateSummary t : templates) {
            names.put(t.id(), t.name());
        }
        boolean anyWorkout = false;
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (RoutineSlot slot : state.slots()) {
            if (slot.isWorkout()) {
                anyWorkout = true;
            }
            ItemRoutineSlotBinding row = ItemRoutineSlotBinding.inflate(
                    inflater, binding.slotsContainer, false);
            String dayLabel = state.kind() == RoutineKind.WEEKLY
                    ? SchedulePreviewFormatter.weekdayLabel(getResources(), slot.dayIndex())
                    : getString(R.string.routine_editor_day_number, slot.dayIndex() + 1);
            row.slotDayLabel.setText(dayLabel);

            String buttonLabel = slot.isRest()
                    ? getString(R.string.routine_editor_slot_rest)
                    : SchedulePreviewFormatter.workoutName(
                            getResources(), slot.label(), slot.templateId(), names);
            row.slotTemplateButton.setText(buttonLabel);
            row.slotTemplateButton.setOnClickListener(v -> openSlotPicker(slot.dayIndex(), dayLabel));
            binding.slotsContainer.addView(row.getRoot());
        }
        if (anyWorkout) {
            binding.slotsError.setVisibility(View.GONE);
        }
    }

    private void openSlotPicker(int dayIndex, String dayLabel) {
        dismissDialog();
        String[] labels = new String[templates.size() + 1];
        labels[0] = getString(R.string.routine_editor_slot_rest);
        for (int i = 0; i < templates.size(); i++) {
            labels[i + 1] = templates.get(i).name();
        }
        openDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.routine_editor_slot_pick_title, dayLabel))
                .setItems(labels, (dialog, which) -> {
                    if (which == 0) {
                        viewModel.setSlot(dayIndex, null, null);
                    } else {
                        TemplateSummary picked = templates.get(which - 1);
                        viewModel.setSlot(dayIndex, picked.id(), picked.name());
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openAnchorPicker() {
        RoutineEditorViewModel.DraftState cur = viewModel.draft().getValue();
        if (cur == null) {
            return;
        }
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.routine_editor_anchor_picker_title)
                .setSelection(PickedDays.millisOf(cur.anchorDate()))
                .build();
        listenToPicker(picker);
        picker.show(getChildFragmentManager(), DATE_PICKER_TAG);
    }

    private void listenToPicker(MaterialDatePicker<Long> picker) {
        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection != null && viewModel != null) {
                // MaterialDatePicker always emits UTC midnight millis; decode with UTC via PickedDays.
                viewModel.setAnchorDate(PickedDays.of(selection));
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static MaterialDatePicker<Long> asDatePicker(Fragment fragment) {
        return (MaterialDatePicker<Long>) fragment;
    }

    private void attemptSave() {
        RoutineEditorViewModel.DraftState cur = viewModel.draft().getValue();
        if (cur == null) {
            return;
        }
        binding.nameLayout.setError(null);
        binding.slotsError.setVisibility(View.GONE);
        binding.reminderTimeLayout.setError(null);
        binding.reminderLeadLayout.setError(null);

        String name = binding.nameInput.getText() == null
                ? "" : binding.nameInput.getText().toString().trim();
        if (name.isEmpty() || name.length() > RoutineRules.MAX_NAME_LENGTH) {
            binding.nameLayout.setError(getString(R.string.routine_editor_error_name));
            return;
        }

        boolean hasWorkout = false;
        for (RoutineSlot slot : cur.slots()) {
            if (slot.isWorkout()) {
                hasWorkout = true;
                break;
            }
        }
        if (!hasWorkout) {
            binding.slotsError.setVisibility(View.VISIBLE);
            return;
        }

        LocalTime time = cur.reminderTime();
        int lead = cur.reminderLeadMinutes();
        if (binding.switchReminder.isChecked()) {
            String rawTime = binding.reminderTimeInput.getText() == null
                    ? "" : binding.reminderTimeInput.getText().toString().trim();
            try {
                time = LocalTime.parse(rawTime, TIME_INPUT_FORMAT);
            } catch (DateTimeParseException e) {
                binding.reminderTimeLayout.setError(getString(R.string.routine_editor_error_time));
                return;
            }
            String rawLead = binding.reminderLeadInput.getText() == null
                    ? "" : binding.reminderLeadInput.getText().toString().trim();
            try {
                lead = rawLead.isEmpty() ? 0 : Integer.parseInt(rawLead);
                if (lead < 0 || lead > RoutineRules.MAX_REMINDER_LEAD_MINUTES) {
                    binding.reminderLeadLayout.setError(
                            getString(R.string.routine_editor_error_lead));
                    return;
                }
            } catch (NumberFormatException e) {
                binding.reminderLeadLayout.setError(getString(R.string.routine_editor_error_lead));
                return;
            }
        }

        viewModel.save(name, time, lead);
    }

    private void updateTitle(boolean isEdit) {
        if (getActivity() instanceof AppCompatActivity activity) {
            ActionBar bar = activity.getSupportActionBar();
            if (bar != null) {
                bar.setTitle(isEdit
                        ? R.string.routine_editor_edit_title
                        : R.string.routine_editor_new_title);
            }
        }
    }

    private static boolean isBlank(@Nullable Editable text) {
        return text == null || text.toString().trim().isEmpty();
    }

    private void dismissDialog() {
        if (openDialog != null && openDialog.isShowing()) {
            openDialog.dismiss();
        }
        openDialog = null;
    }

    @Override
    public void onDestroyView() {
        dismissDialog();
        binding = null;
        super.onDestroyView();
    }
}
