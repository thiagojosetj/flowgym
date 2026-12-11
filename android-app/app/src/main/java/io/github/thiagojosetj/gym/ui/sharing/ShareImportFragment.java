package io.github.thiagojosetj.gym.ui.sharing;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.snackbar.Snackbar;

import java.util.List;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ImportResult;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ResolvedShare;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;
import io.github.thiagojosetj.gym.databinding.FragmentShareImportBinding;
import io.github.thiagojosetj.gym.domain.sharing.ShareImportPlanner.ShareImportPreview;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateExerciseSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Resolves a shared code or deep link, displays an honest preview before writing anything, and
 * imports an independent local copy on explicit confirmation (PRODUCT_SPEC §14, ADR-0047).
 */
public class ShareImportFragment extends Fragment {

    public static final String ARG_INITIAL_CODE_OR_LINK = "initialCodeOrLink";

    private FragmentShareImportBinding binding;
    private ShareImportViewModel viewModel;

    public static Bundle args(@Nullable String initialCodeOrLink) {
        Bundle b = new Bundle();
        b.putString(ARG_INITIAL_CODE_OR_LINK, initialCodeOrLink);
        return b;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentShareImportBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(
                ShareImportViewModel.class, () -> new ShareImportViewModel(app.sharing)))
                .get(ShareImportViewModel.class);

        binding.buttonLookup.setOnClickListener(v -> triggerLookup());
        binding.inputCode.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                triggerLookup();
                return true;
            }
            return false;
        });
        binding.buttonConfirmImport.setOnClickListener(v -> viewModel.confirmImport());

        viewModel.state().observe(getViewLifecycleOwner(), this::render);
        viewModel.imported().observe(getViewLifecycleOwner(), event -> {
            ImportResult result = event.consume();
            if (result == null || !isAdded() || binding == null) {
                return;
            }
            String message = result.kind == ShareKind.ROUTINE
                    ? getString(R.string.share_import_success_routine, result.title)
                    : getString(R.string.share_import_success_template, result.title);
            Snackbar.make(requireActivity().findViewById(android.R.id.content),
                    message, Snackbar.LENGTH_LONG).show();
            NavHostFragment.findNavController(this).popBackStack();
        });

        String initial = getArguments() == null
                ? null : getArguments().getString(ARG_INITIAL_CODE_OR_LINK);
        if (initial != null && !initial.trim().isEmpty()) {
            binding.inputCode.setText(initial.trim());
            viewModel.maybeAutoLookup(initial.trim());
        }
    }

    private void triggerLookup() {
        String text = binding.inputCode.getText() == null
                ? "" : binding.inputCode.getText().toString();
        viewModel.lookup(text);
    }

    private void render(ShareImportViewModel.UiState state) {
        binding.buttonLookup.setEnabled(!state.loading && !state.importing);
        binding.buttonLookup.setText(state.loading
                ? R.string.share_import_loading
                : R.string.share_import_search_button);

        if (state.error != null) {
            binding.importErrorText.setText(mapError(state.error));
            binding.importErrorText.setVisibility(View.VISIBLE);
        } else {
            binding.importErrorText.setVisibility(View.GONE);
        }

        if (state.resolved == null) {
            binding.previewCard.setVisibility(View.GONE);
            return;
        }
        renderPreview(state.resolved, state.importing);
    }

    private void renderPreview(ResolvedShare resolved, boolean importing) {
        ShareImportPreview preview = resolved.preview;
        binding.previewCard.setVisibility(View.VISIBLE);
        binding.previewKindLabel.setText(preview.kind() == ShareKind.ROUTINE
                ? R.string.share_import_kind_routine
                : R.string.share_import_kind_template);
        binding.previewTitle.setText(preview.title());

        if (preview.kind() == ShareKind.WORKOUT_TEMPLATE) {
            String exCount = getResources().getQuantityString(
                    R.plurals.template_exercise_count, preview.exerciseCount(), preview.exerciseCount());
            String setCount = getResources().getQuantityString(
                    R.plurals.template_set_count, preview.setCount(), preview.setCount());
            binding.previewSummary.setText(getString(R.string.template_summary_line, exCount, setCount));
        } else {
            String tplCount = getResources().getQuantityString(
                    R.plurals.share_import_routine_templates_count,
                    preview.templateCount(), preview.templateCount());
            String dayCount = getResources().getQuantityString(
                    R.plurals.share_import_routine_slots_count,
                    preview.routineSlotCount(), preview.routineSlotCount());
            String exCount = getResources().getQuantityString(
                    R.plurals.template_exercise_count, preview.exerciseCount(), preview.exerciseCount());
            binding.previewSummary.setText(getString(
                    R.string.share_import_routine_summary, tplCount, dayCount, exCount));
        }

        binding.previewWeightsStatus.setText(preview.includesPlannedWeights()
                ? R.string.share_import_weights_included
                : R.string.share_import_weights_omitted);
        binding.previewNotesStatus.setText(preview.includesNotes()
                ? R.string.share_import_notes_included
                : R.string.share_import_notes_omitted);

        binding.previewItemsList.setText(buildItemsText(resolved));

        List<String> newCustom = preview.newCustomExerciseNames();
        if (newCustom.isEmpty()) {
            binding.previewCustomExercisesNotice.setVisibility(View.GONE);
        } else {
            String joined = String.join(", ", newCustom);
            binding.previewCustomExercisesNotice.setText(getResources().getQuantityString(
                    R.plurals.share_import_custom_exercises_notice,
                    newCustom.size(), newCustom.size(), joined));
            binding.previewCustomExercisesNotice.setVisibility(View.VISIBLE);
        }

        binding.buttonConfirmImport.setEnabled(!importing);
        binding.buttonConfirmImport.setText(importing
                ? R.string.share_import_importing
                : R.string.share_import_confirm_button);
    }

    private String buildItemsText(ResolvedShare resolved) {
        StringBuilder sb = new StringBuilder();
        if (resolved.remote.kind == ShareKind.WORKOUT_TEMPLATE && resolved.remote.template != null) {
            appendTemplateExercises(sb, resolved.remote.template);
        } else if (resolved.remote.kind == ShareKind.ROUTINE && resolved.remote.routine != null) {
            SharedRoutineSnapshot routine = resolved.remote.routine;
            for (int i = 0; i < routine.templates().size(); i++) {
                SharedTemplateSnapshot tpl = routine.templates().get(i);
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append("• ").append(tpl.name());
                String exCount = getResources().getQuantityString(
                        R.plurals.template_exercise_count, tpl.exercises().size(), tpl.exercises().size());
                sb.append(" (").append(exCount).append(')');
            }
        }
        return sb.toString();
    }

    private void appendTemplateExercises(StringBuilder sb, SharedTemplateSnapshot template) {
        for (SharedTemplateExerciseSnapshot ex : template.exercises()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            String setCount = getResources().getQuantityString(
                    R.plurals.template_set_count, ex.sets().size(), ex.sets().size());
            sb.append("• ").append(ex.exercise().name()).append(" (").append(setCount).append(')');
        }
    }

    private String mapError(ShareFailure failure) {
        return mapError(getResources(), failure);
    }

    static String mapError(android.content.res.Resources resources, ShareFailure failure) {
        switch (failure) {
            case INVALID_CODE:
                return resources.getString(R.string.share_import_error_invalid_code);
            case NOT_FOUND:
                return resources.getString(R.string.share_import_error_not_found);
            case REVOKED:
                return resources.getString(R.string.share_import_error_revoked);
            case EXPIRED:
                return resources.getString(R.string.share_import_error_expired);
            case RATE_LIMITED:
                return resources.getString(R.string.share_error_rate_limited);
            case OFFLINE:
                return resources.getString(R.string.share_error_offline);
            default:
                return resources.getString(R.string.share_error_server);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
