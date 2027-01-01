package io.github.thiagojosetj.gym.ui.library;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.FragmentExerciseDetailBinding;
import io.github.thiagojosetj.gym.domain.library.ExerciseDetail;
import io.github.thiagojosetj.gym.domain.library.MuscleLink;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.ui.common.SafeNavigation;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;
import io.github.thiagojosetj.gym.ui.library.motion.MotionView;
import io.github.thiagojosetj.gym.ui.progress.ExerciseProgressFragment;

/** Exercise detail (PRODUCT_SPEC LIB-04, LIB-06): primary muscle highlighted, secondaries smaller. */
public class ExerciseDetailFragment extends Fragment {

    public static final String RESULT_DELETED_KEY = "exercise_deleted";
    public static final String RESULT_EXERCISE_ID = "exercise_id";
    private static final String ARG_EXERCISE_ID = "exerciseId";

    private FragmentExerciseDetailBinding binding;
    private ExerciseDetailViewModel viewModel;
    private String exerciseId;
    @Nullable
    private ExerciseDetail currentDetail;

    /** Navigation arguments for this screen (ADR-0018). */
    public static Bundle args(String exerciseId) {
        Bundle bundle = new Bundle();
        bundle.putString(ARG_EXERCISE_ID, exerciseId);
        return bundle;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        exerciseId = requireArguments().getString(ARG_EXERCISE_ID);
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(
                ExerciseDetailViewModel.class, () -> new ExerciseDetailViewModel(app.exercises, exerciseId)))
                .get(ExerciseDetailViewModel.class);
        getParentFragmentManager().setFragmentResultListener(
                ExerciseEditorFragment.RESULT_SAVED_KEY, this, (key, result) -> viewModel.reload());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentExerciseDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.openProgress.setOnClickListener(v -> SafeNavigation.navigate(this,
                R.id.action_detail_to_exercise_progress,
                ExerciseProgressFragment.args(exerciseId)));

        addMenu();

        viewModel.state().observe(getViewLifecycleOwner(), state -> {
            if (state.loading()) {
                return;
            }
            currentDetail = state.detail();
            requireActivity().invalidateMenu();
            if (state.detail() == null) {
                binding.notFound.setVisibility(View.VISIBLE);
                binding.content.setVisibility(View.GONE);
            } else {
                bind(state.detail());
                binding.notFound.setVisibility(View.GONE);
                binding.content.setVisibility(View.VISIBLE);
            }
        });

        viewModel.deleteOutcome().observe(getViewLifecycleOwner(), event -> {
            ExerciseDetailViewModel.DeleteOutcome outcome = event.consume();
            if (outcome == null) {
                return;
            }
            if (outcome == ExerciseDetailViewModel.DeleteOutcome.DELETED) {
                Bundle result = new Bundle();
                result.putString(RESULT_EXERCISE_ID, exerciseId);
                getParentFragmentManager().setFragmentResult(RESULT_DELETED_KEY, result);
                NavHostFragment.findNavController(this).popBackStack();
            } else {
                Snackbar.make(binding.getRoot(), R.string.exercise_delete_failed, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void addMenu() {
        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_exercise_detail, menu);
            }

            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                boolean custom = currentDetail != null && currentDetail.custom();
                MenuItem edit = menu.findItem(R.id.action_edit);
                MenuItem delete = menu.findItem(R.id.action_delete);
                if (edit != null) {
                    edit.setVisible(custom);
                }
                if (delete != null) {
                    delete.setVisible(custom);
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (currentDetail == null || !currentDetail.custom()) {
                    return false;
                }
                int id = item.getItemId();
                if (id == R.id.action_edit) {
                    SafeNavigation.navigate(ExerciseDetailFragment.this,
                            R.id.action_detail_to_exercise_editor,
                            ExerciseEditorFragment.args(exerciseId));
                    return true;
                }
                if (id == R.id.action_delete) {
                    confirmDelete(currentDetail);
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    private void confirmDelete(ExerciseDetail detail) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.exercise_delete_title)
                .setMessage(getString(R.string.exercise_delete_message, detail.name()))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (dialog, which) -> viewModel.delete())
                .show();
    }

    private void bind(ExerciseDetail detail) {
        String separator = getString(R.string.separator_dot);
        binding.name.setText(detail.name());
        binding.customBadge.setVisibility(detail.custom() ? View.VISIBLE : View.GONE);
        setOptional(binding.description, null, detail.description());
        bindMotion(detail);

        List<String> primaries = new ArrayList<>();
        for (MuscleLink link : detail.primaryMuscles()) {
            primaries.add(link.qualifiedName());
        }
        binding.primaryMuscles.setText(String.join("\n", primaries));

        binding.secondaryChips.removeAllViews();
        for (MuscleLink link : detail.secondaryMuscles()) {
            Chip chip = new Chip(requireContext());
            chip.setText(link.name());
            chip.setClickable(false);
            chip.setCheckable(false);
            chip.setFocusable(false);
            binding.secondaryChips.addView(chip);
        }
        boolean hasSecondary = !detail.secondaryMuscles().isEmpty();
        binding.secondaryTitle.setVisibility(hasSecondary ? View.VISIBLE : View.GONE);
        binding.secondaryChips.setVisibility(hasSecondary ? View.VISIBLE : View.GONE);

        boolean hasEquipment = !detail.equipmentNames().isEmpty();
        binding.equipmentTitle.setVisibility(hasEquipment ? View.VISIBLE : View.GONE);
        binding.equipment.setVisibility(hasEquipment ? View.VISIBLE : View.GONE);
        binding.equipment.setText(String.join(separator, detail.equipmentNames()));
        binding.logging.setText(loggingGuidance(detail));

        binding.steps.removeAllViews();
        int number = 1;
        for (String step : detail.instructionSteps()) {
            TextView row = (TextView) getLayoutInflater().inflate(R.layout.view_instruction_step, binding.steps, false);
            row.setText(getString(R.string.detail_step, number++, step));
            binding.steps.addView(row);
        }
        binding.howToTitle.setVisibility(detail.instructionSteps().isEmpty() ? View.GONE : View.VISIBLE);

        setOptional(binding.tips, binding.tipsTitle, detail.tips());
        setOptional(binding.mistakes, binding.mistakesTitle, detail.commonMistakes());
        setOptional(binding.notes, binding.notesTitle, detail.notes());
    }

    private void bindMotion(ExerciseDetail detail) {
        boolean available = MotionView.bind(detail.custom() ? null : detail.catalogCode(),
                binding.motionFirst, binding.motionSecond);
        binding.motionSection.setVisibility(available ? View.VISIBLE : View.GONE);
        if (!available) {
            binding.motionFirstCaption.setText(null);
            binding.motionSecondCaption.setText(null);
            return;
        }
        binding.motionTitle.setText(binding.motionFirst.viewedFromAbove()
                ? R.string.detail_motion_above : R.string.detail_motion_title);
        binding.motionFirstCaption.setText(binding.motionFirst.caption());
        binding.motionSecondCaption.setText(binding.motionSecond.caption());

        android.content.res.Configuration config = getResources().getConfiguration();
        boolean stacked = config.screenWidthDp < 360 || config.fontScale >= 1.5f;
        binding.motionPositions.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        setPositionSize(binding.motionFirstPosition, stacked);
        setPositionSize(binding.motionSecondPosition, stacked);
    }

    private static void setPositionSize(View position, boolean stacked) {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) position.getLayoutParams();
        params.width = stacked ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
        params.weight = stacked ? 0 : 1;
        position.setLayoutParams(params);
    }

    /** Explains how loads and sides are recorded for this exercise (PRODUCT_SPEC §6.4). */
    private String loggingGuidance(ExerciseDetail detail) {
        List<String> lines = new ArrayList<>();
        switch (detail.trackingType()) {
            case BODYWEIGHT_REPS -> lines.add(getString(R.string.detail_logging_bodyweight));
            case DURATION -> lines.add(getString(R.string.detail_logging_duration));
            case REPS_ONLY -> lines.add(getString(R.string.detail_logging_reps_only));
            case WEIGHT_REPS, WEIGHT_DURATION -> lines.add(getString(detail.loadBasis() == LoadBasis.PER_IMPLEMENT
                    ? R.string.detail_logging_per_implement
                    : R.string.detail_logging_total));
        }
        if (detail.laterality() == Laterality.UNILATERAL) {
            lines.add(getString(R.string.detail_logging_unilateral));
        }
        return String.join("\n\n", lines);
    }

    private static void setOptional(TextView body, @Nullable View title, @Nullable String text) {
        boolean visible = text != null && !text.trim().isEmpty();
        body.setText(visible ? text : null);
        body.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (title != null) {
            title.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
