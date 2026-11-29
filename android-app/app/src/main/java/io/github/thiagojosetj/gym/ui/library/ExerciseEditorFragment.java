package io.github.thiagojosetj.gym.ui.library;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.FragmentExerciseEditorBinding;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.Equipment;
import io.github.thiagojosetj.gym.domain.library.ExerciseRules;
import io.github.thiagojosetj.gym.domain.library.MuscleGroup;
import io.github.thiagojosetj.gym.domain.library.MuscleNode;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/** Create or edit a custom exercise (PRODUCT_SPEC LIB-06). */
public class ExerciseEditorFragment extends Fragment {

    public static final String RESULT_SAVED_KEY = "exercise_saved";
    private static final String ARG_EXERCISE_ID = "exerciseId";

    private FragmentExerciseEditorBinding binding;
    private ExerciseEditorViewModel viewModel;
    private OnBackPressedCallback discardGuard;
    private Boolean menuEditable;
    private boolean syncing;

    private List<MuscleGroup> muscleGroups = Collections.emptyList();
    private List<Equipment> equipment = Collections.emptyList();
    @Nullable
    private ExerciseEditorState lastState;

    /** Navigation arguments: null id = new custom exercise (ADR-0018). */
    public static Bundle args(@Nullable String exerciseId) {
        Bundle bundle = new Bundle();
        bundle.putString(ARG_EXERCISE_ID, exerciseId);
        return bundle;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppContainer app = ViewModelFactories.container(this);
        String exerciseId = getArguments() == null ? null : getArguments().getString(ARG_EXERCISE_ID);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(
                ExerciseEditorViewModel.class,
                () -> new ExerciseEditorViewModel(app.exercises, app.ids, exerciseId)))
                .get(ExerciseEditorViewModel.class);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentExerciseEditorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        bindInputs();
        addSaveMenu();

        discardGuard = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                confirmDiscard();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), discardGuard);

        viewModel.muscleGroups().observe(getViewLifecycleOwner(), groups -> {
            muscleGroups = groups == null ? Collections.emptyList() : groups;
            if (lastState != null) {
                renderSelections(lastState);
            }
        });
        viewModel.equipment().observe(getViewLifecycleOwner(), items -> {
            equipment = items == null ? Collections.emptyList() : items;
            if (lastState != null) {
                renderSelections(lastState);
            }
        });
        viewModel.state().observe(getViewLifecycleOwner(), this::render);
        viewModel.events().observe(getViewLifecycleOwner(), event -> {
            ExerciseEditorViewModel.EditorEvent e = event.consume();
            if (e == null) {
                return;
            }
            if (e == ExerciseEditorViewModel.EditorEvent.SAVED) {
                discardGuard.setEnabled(false);
                getParentFragmentManager().setFragmentResult(RESULT_SAVED_KEY, Bundle.EMPTY);
                NavHostFragment.findNavController(this).popBackStack();
            } else if (e == ExerciseEditorViewModel.EditorEvent.SAVE_FAILED) {
                Snackbar.make(binding.getRoot(), R.string.exercise_editor_error_save,
                        Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void bindInputs() {
        watchText(binding.nameInput, viewModel::rename);
        watchText(binding.aliasesInput, viewModel::setAliases);
        watchText(binding.descriptionInput, viewModel::setDescription);
        watchText(binding.instructionsInput, viewModel::setInstructions);
        watchText(binding.tipsInput, viewModel::setTips);
        watchText(binding.mistakesInput, viewModel::setCommonMistakes);
        watchText(binding.notesInput, viewModel::setNotes);

        binding.buttonPickPrimary.setOnClickListener(v -> showMusclePicker(true));
        binding.buttonPickSecondary.setOnClickListener(v -> showMusclePicker(false));
        binding.buttonPickEquipment.setOnClickListener(v -> showEquipmentPicker());

        binding.trackingGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (syncing) {
                return;
            }
            if (checkedId == R.id.tracking_weight_reps) {
                viewModel.setTrackingType(TrackingType.WEIGHT_REPS);
            } else if (checkedId == R.id.tracking_bodyweight_reps) {
                viewModel.setTrackingType(TrackingType.BODYWEIGHT_REPS);
            } else if (checkedId == R.id.tracking_reps_only) {
                viewModel.setTrackingType(TrackingType.REPS_ONLY);
            } else if (checkedId == R.id.tracking_duration) {
                viewModel.setTrackingType(TrackingType.DURATION);
            } else if (checkedId == R.id.tracking_weight_duration) {
                viewModel.setTrackingType(TrackingType.WEIGHT_DURATION);
            }
        });

        binding.loadBasisGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (syncing) {
                return;
            }
            if (checkedId == R.id.load_basis_total) {
                viewModel.setLoadBasis(LoadBasis.TOTAL);
            } else if (checkedId == R.id.load_basis_per_implement) {
                viewModel.setLoadBasis(LoadBasis.PER_IMPLEMENT);
            }
        });

        binding.implementCountGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (syncing) {
                return;
            }
            if (checkedId == R.id.implement_count_two) {
                viewModel.setImplementCount(2);
            } else if (checkedId == R.id.implement_count_one) {
                viewModel.setImplementCount(1);
            }
        });

        binding.lateralityGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (syncing) {
                return;
            }
            if (checkedId == R.id.laterality_bilateral) {
                viewModel.setLaterality(Laterality.BILATERAL);
            } else if (checkedId == R.id.laterality_unilateral) {
                viewModel.setLaterality(Laterality.UNILATERAL);
            }
        });
    }

    private void watchText(EditText input, Consumer<String> setter) {
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!syncing) {
                    setter.accept(s.toString());
                }
            }
        });
    }

    private void addSaveMenu() {
        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_exercise_editor, menu);
            }

            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                ExerciseEditorState state = viewModel.state().getValue();
                MenuItem save = menu.findItem(R.id.action_save);
                if (save != null) {
                    save.setEnabled(state != null && state.editable());
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.action_save) {
                    save();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    private void save() {
        viewModel.save();
        ExerciseEditorState state = viewModel.state().getValue();
        if (state == null || state.errors().isEmpty()) {
            return;
        }
        View target = firstErrorView(state.errors());
        if (target != null) {
            binding.scroll.smoothScrollTo(0, target.getTop());
        }
    }

    @Nullable
    private View firstErrorView(List<CustomExerciseDraft.Error> errors) {
        if (errors.contains(CustomExerciseDraft.Error.NAME_BLANK)
                || errors.contains(CustomExerciseDraft.Error.NAME_TOO_LONG)) {
            return binding.nameLayout;
        }
        if (errors.contains(CustomExerciseDraft.Error.ALIASES_TOO_LONG)) {
            return binding.aliasesLayout;
        }
        if (errors.contains(CustomExerciseDraft.Error.NO_PRIMARY_MUSCLE)
                || errors.contains(CustomExerciseDraft.Error.TOO_MANY_PRIMARY_MUSCLES)) {
            return binding.primaryMusclesError;
        }
        if (errors.contains(CustomExerciseDraft.Error.TOO_MANY_SECONDARY_MUSCLES)) {
            return binding.secondaryMusclesError;
        }
        if (errors.contains(CustomExerciseDraft.Error.TOO_MANY_EQUIPMENT)) {
            return binding.equipmentError;
        }
        if (errors.contains(CustomExerciseDraft.Error.DESCRIPTION_TOO_LONG)) {
            return binding.descriptionLayout;
        }
        if (errors.contains(CustomExerciseDraft.Error.INSTRUCTIONS_TOO_LONG)) {
            return binding.instructionsLayout;
        }
        if (errors.contains(CustomExerciseDraft.Error.TIPS_TOO_LONG)) {
            return binding.tipsLayout;
        }
        if (errors.contains(CustomExerciseDraft.Error.COMMON_MISTAKES_TOO_LONG)) {
            return binding.mistakesLayout;
        }
        if (errors.contains(CustomExerciseDraft.Error.NOTES_TOO_LONG)) {
            return binding.notesLayout;
        }
        return null;
    }

    private void render(ExerciseEditorState state) {
        lastState = state;
        ActionBar actionBar = ((AppCompatActivity) requireActivity()).getSupportActionBar();
        if (actionBar != null) {
            actionBar.setTitle(state.isNew() ? R.string.title_exercise_new : R.string.title_exercise_edit);
        }

        boolean loading = state.status() == ExerciseEditorState.Status.LOADING
                || state.status() == ExerciseEditorState.Status.SAVING;
        binding.progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        boolean failed = state.status() == ExerciseEditorState.Status.LOAD_FAILED;
        binding.loadError.setVisibility(failed ? View.VISIBLE : View.GONE);
        binding.scroll.setVisibility(failed ? View.GONE : View.VISIBLE);

        syncing = true;
        try {
            setTextIfDifferent(binding.nameInput, state.name());
            setTextIfDifferent(binding.aliasesInput, state.aliases());
            setTextIfDifferent(binding.descriptionInput, state.description());
            setTextIfDifferent(binding.instructionsInput, state.instructions());
            setTextIfDifferent(binding.tipsInput, state.tips());
            setTextIfDifferent(binding.mistakesInput, state.commonMistakes());
            setTextIfDifferent(binding.notesInput, state.notes());

            checkRadio(binding.trackingGroup, switch (state.trackingType()) {
                case WEIGHT_REPS -> R.id.tracking_weight_reps;
                case BODYWEIGHT_REPS -> R.id.tracking_bodyweight_reps;
                case REPS_ONLY -> R.id.tracking_reps_only;
                case DURATION -> R.id.tracking_duration;
                case WEIGHT_DURATION -> R.id.tracking_weight_duration;
            });

            binding.loadBasisSection.setVisibility(state.supportsLoadBasis() ? View.VISIBLE : View.GONE);
            checkRadio(binding.loadBasisGroup, state.loadBasis() == LoadBasis.PER_IMPLEMENT
                    ? R.id.load_basis_per_implement
                    : R.id.load_basis_total);

            boolean showImplementCount = state.supportsLoadBasis()
                    && state.loadBasis() == LoadBasis.PER_IMPLEMENT;
            binding.implementCountSection.setVisibility(showImplementCount ? View.VISIBLE : View.GONE);
            checkRadio(binding.implementCountGroup, state.implementCount() == 1
                    ? R.id.implement_count_one
                    : R.id.implement_count_two);

            checkRadio(binding.lateralityGroup, state.laterality() == Laterality.UNILATERAL
                    ? R.id.laterality_unilateral
                    : R.id.laterality_bilateral);
        } finally {
            syncing = false;
        }

        renderSelections(state);
        renderErrors(state.errors());
        setEditable(state.editable());

        discardGuard.setEnabled(state.editable() && viewModel.hasUnsavedChanges());
        if (menuEditable == null || menuEditable != state.editable()) {
            menuEditable = state.editable();
            requireActivity().invalidateMenu();
        }
    }

    private void renderSelections(ExerciseEditorState state) {
        Map<String, String> muscleLabels = new HashMap<>();
        for (MuscleOption option : allMuscleOptions()) {
            muscleLabels.put(option.id, option.label);
        }
        Map<String, String> equipmentLabels = new HashMap<>();
        for (Equipment eq : equipment) {
            equipmentLabels.put(eq.id(), eq.name());
        }
        binding.primaryMusclesSummary.setText(formatSelected(state.primaryMuscleIds(), muscleLabels));
        binding.secondaryMusclesSummary.setText(formatSelected(state.secondaryMuscleIds(), muscleLabels));
        binding.equipmentSummary.setText(formatSelected(state.equipmentIds(), equipmentLabels));
    }

    private String formatSelected(List<String> ids, Map<String, String> labels) {
        if (ids.isEmpty()) {
            return getString(R.string.exercise_editor_none_selected);
        }
        List<String> names = new ArrayList<>(ids.size());
        for (String id : ids) {
            String label = labels.get(id);
            if (label != null) {
                names.add(label);
            }
        }
        return names.isEmpty()
                ? getString(R.string.exercise_editor_none_selected)
                : String.join(getString(R.string.separator_dot), names);
    }

    private void renderErrors(List<CustomExerciseDraft.Error> errors) {
        binding.nameLayout.setError(firstError(errors,
                CustomExerciseDraft.Error.NAME_BLANK,
                getString(R.string.exercise_editor_error_name_blank),
                CustomExerciseDraft.Error.NAME_TOO_LONG,
                getResources().getQuantityString(R.plurals.editor_error_name_too_long,
                        ExerciseRules.MAX_NAME_LENGTH, ExerciseRules.MAX_NAME_LENGTH)));

        binding.aliasesLayout.setError(errors.contains(CustomExerciseDraft.Error.ALIASES_TOO_LONG)
                ? getString(R.string.editor_error_text_too_long) : null);
        binding.descriptionLayout.setError(errors.contains(CustomExerciseDraft.Error.DESCRIPTION_TOO_LONG)
                ? getString(R.string.editor_error_text_too_long) : null);
        binding.instructionsLayout.setError(errors.contains(CustomExerciseDraft.Error.INSTRUCTIONS_TOO_LONG)
                ? getString(R.string.editor_error_text_too_long) : null);
        binding.tipsLayout.setError(errors.contains(CustomExerciseDraft.Error.TIPS_TOO_LONG)
                ? getString(R.string.editor_error_text_too_long) : null);
        binding.mistakesLayout.setError(errors.contains(CustomExerciseDraft.Error.COMMON_MISTAKES_TOO_LONG)
                ? getString(R.string.editor_error_text_too_long) : null);
        binding.notesLayout.setError(errors.contains(CustomExerciseDraft.Error.NOTES_TOO_LONG)
                ? getString(R.string.editor_error_text_too_long) : null);

        setErrorText(binding.primaryMusclesError, firstError(errors,
                CustomExerciseDraft.Error.NO_PRIMARY_MUSCLE,
                getString(R.string.exercise_editor_error_no_primary),
                CustomExerciseDraft.Error.TOO_MANY_PRIMARY_MUSCLES,
                getResources().getQuantityString(R.plurals.exercise_editor_error_too_many_primary,
                        ExerciseRules.MAX_PRIMARY_MUSCLES, ExerciseRules.MAX_PRIMARY_MUSCLES)));

        setErrorText(binding.secondaryMusclesError,
                errors.contains(CustomExerciseDraft.Error.TOO_MANY_SECONDARY_MUSCLES)
                        ? getResources().getQuantityString(R.plurals.exercise_editor_error_too_many_secondary,
                                ExerciseRules.MAX_SECONDARY_MUSCLES, ExerciseRules.MAX_SECONDARY_MUSCLES)
                        : null);

        setErrorText(binding.equipmentError,
                errors.contains(CustomExerciseDraft.Error.TOO_MANY_EQUIPMENT)
                        ? getResources().getQuantityString(R.plurals.exercise_editor_error_too_many_equipment,
                                ExerciseRules.MAX_EQUIPMENT, ExerciseRules.MAX_EQUIPMENT)
                        : null);
    }

    @Nullable
    private static String firstError(List<CustomExerciseDraft.Error> errors,
                                     CustomExerciseDraft.Error first, String firstMessage,
                                     CustomExerciseDraft.Error second, String secondMessage) {
        if (errors.contains(first)) {
            return firstMessage;
        }
        if (errors.contains(second)) {
            return secondMessage;
        }
        return null;
    }

    private static void setErrorText(TextView view, @Nullable String text) {
        view.setText(text);
        view.setVisibility(text == null ? View.GONE : View.VISIBLE);
    }

    private void setEditable(boolean editable) {
        binding.nameInput.setEnabled(editable);
        binding.aliasesInput.setEnabled(editable);
        binding.descriptionInput.setEnabled(editable);
        binding.instructionsInput.setEnabled(editable);
        binding.tipsInput.setEnabled(editable);
        binding.mistakesInput.setEnabled(editable);
        binding.notesInput.setEnabled(editable);
        binding.buttonPickPrimary.setEnabled(editable);
        binding.buttonPickSecondary.setEnabled(editable);
        binding.buttonPickEquipment.setEnabled(editable);
        setGroupEnabled(binding.trackingGroup, editable);
        setGroupEnabled(binding.loadBasisGroup, editable);
        setGroupEnabled(binding.implementCountGroup, editable);
        setGroupEnabled(binding.lateralityGroup, editable);
    }

    private static void setGroupEnabled(RadioGroup group, boolean enabled) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof RadioButton) {
                child.setEnabled(enabled);
            }
        }
    }

    private void showMusclePicker(boolean primary) {
        if (muscleGroups.isEmpty() || lastState == null) {
            return;
        }
        Set<String> excluded = primary
                ? Collections.emptySet()
                : new HashSet<>(lastState.primaryMuscleIds());
        List<MuscleOption> options = new ArrayList<>();
        for (MuscleOption option : allMuscleOptions()) {
            if (!excluded.contains(option.id)) {
                options.add(option);
            }
        }
        if (options.isEmpty()) {
            return;
        }
        List<String> currentOrder = primary
                ? lastState.primaryMuscleIds()
                : lastState.secondaryMuscleIds();
        String[] labels = new String[options.size()];
        boolean[] checked = new boolean[options.size()];
        Set<String> currentSet = new HashSet<>(currentOrder);
        List<String> optionIds = new ArrayList<>(options.size());
        for (int i = 0; i < options.size(); i++) {
            labels[i] = options.get(i).label;
            optionIds.add(options.get(i).id);
            checked[i] = currentSet.contains(options.get(i).id);
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(primary
                        ? R.string.exercise_editor_primary_muscles
                        : R.string.exercise_editor_secondary_muscles)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_apply, (d, which) -> {
                    List<String> picked = orderedSelection(optionIds, checked, currentOrder);
                    if (primary) {
                        viewModel.setPrimaryMuscles(picked);
                    } else {
                        viewModel.setSecondaryMuscles(picked);
                    }
                })
                .show();
    }

    private void showEquipmentPicker() {
        if (equipment.isEmpty() || lastState == null) {
            return;
        }
        List<String> currentOrder = lastState.equipmentIds();
        String[] labels = new String[equipment.size()];
        boolean[] checked = new boolean[equipment.size()];
        Set<String> currentSet = new HashSet<>(currentOrder);
        List<String> optionIds = new ArrayList<>(equipment.size());
        for (int i = 0; i < equipment.size(); i++) {
            labels[i] = equipment.get(i).name();
            optionIds.add(equipment.get(i).id());
            checked[i] = currentSet.contains(equipment.get(i).id());
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.detail_equipment)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_apply, (d, which) ->
                        viewModel.setEquipment(orderedSelection(optionIds, checked, currentOrder)))
                .show();
    }

    /** Preserves existing order (so the highlighted first item stays first) and appends newly picked items. */
    private static List<String> orderedSelection(List<String> optionIds, boolean[] checked,
                                                 List<String> previousOrder) {
        Set<String> selectedIds = new HashSet<>();
        for (int i = 0; i < checked.length; i++) {
            if (checked[i]) {
                selectedIds.add(optionIds.get(i));
            }
        }
        List<String> result = new ArrayList<>();
        for (String id : previousOrder) {
            if (selectedIds.contains(id)) {
                result.add(id);
            }
        }
        for (int i = 0; i < checked.length; i++) {
            String id = optionIds.get(i);
            if (checked[i] && !result.contains(id)) {
                result.add(id);
            }
        }
        return result;
    }

    private List<MuscleOption> allMuscleOptions() {
        List<MuscleOption> options = new ArrayList<>();
        String separator = getString(R.string.separator_dot);
        for (MuscleGroup group : muscleGroups) {
            options.add(new MuscleOption(group.group().id(), group.group().name()));
            for (MuscleNode sub : group.subgroups()) {
                options.add(new MuscleOption(sub.id(), group.group().name() + separator + sub.name()));
            }
        }
        return options;
    }

    private void confirmDiscard() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.editor_discard_title)
                .setMessage(R.string.editor_discard_message)
                .setNegativeButton(R.string.editor_keep_editing, null)
                .setPositiveButton(R.string.editor_discard, (dialog, which) -> {
                    if (!isAdded()) {
                        return;
                    }
                    discardGuard.setEnabled(false);
                    NavHostFragment.findNavController(this).popBackStack();
                })
                .show();
    }

    /** Never resets text that already matches: keeps cursor and trailing whitespace while typing. */
    private static void setTextIfDifferent(EditText input, @Nullable String value) {
        String target = value == null ? "" : value;
        CharSequence raw = input.getText();
        String current = raw == null ? "" : raw.toString();
        // The draft trims values; don't fight trailing spaces or newlines the user is still typing.
        if (!current.trim().equals(target.trim())) {
            input.setText(target);
        }
    }

    private static void checkRadio(RadioGroup group, int targetId) {
        if (group.getCheckedRadioButtonId() != targetId) {
            group.check(targetId);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private record MuscleOption(String id, String label) {
    }
}
