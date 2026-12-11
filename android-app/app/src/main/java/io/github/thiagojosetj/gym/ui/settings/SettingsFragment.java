package io.github.thiagojosetj.gym.ui.settings;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences.ThemeMode;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences.UiScale;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.repository.AccountRepository.AccountUiState;
import io.github.thiagojosetj.gym.data.repository.AccountRepository.MergeChoice;
import io.github.thiagojosetj.gym.databinding.DialogAccountAuthBinding;
import io.github.thiagojosetj.gym.databinding.FragmentSettingsBinding;
import io.github.thiagojosetj.gym.domain.export.BackupImportReport;
import io.github.thiagojosetj.gym.domain.export.BackupParseException;
import io.github.thiagojosetj.gym.domain.export.UserDataExport;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.Summary;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.domain.template.TemplateRules;
import io.github.thiagojosetj.gym.ui.common.NumberInput;
import io.github.thiagojosetj.gym.ui.common.SafeNavigation;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Preferences. The theme belongs to this device (SharedPreferences); the workout values belong to the
 * account and live in the database, so they will follow the user to another phone (docs/DATABASE.md).
 */
public class SettingsFragment extends Fragment {

    private static final int[] REST_SHORTCUTS = {60, 90, 120, 180};

    private FragmentSettingsBinding binding;
    private SettingsViewModel viewModel;
    /** True while fields are filled from the stored settings, so watchers don't write them back. */
    private boolean updatingViews;

    private final ActivityResultLauncher<String> exportJsonLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"),
            this::onJsonDestinationPicked);

    private final ActivityResultLauncher<String> exportCsvLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"),
            this::onCsvDestinationPicked);

    private final ActivityResultLauncher<String> exportBodyCsvLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/csv"),
            this::onBodyCsvDestinationPicked);

    private final ActivityResultLauncher<String[]> importJsonLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            this::onJsonBackupPicked);

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(SettingsViewModel.class,
                () -> new SettingsViewModel(app.settings, app.routineReminders, app.account, app.export)))
                .get(SettingsViewModel.class);

        setUpTheme(app.uiPreferences);
        setUpUiScale(app.uiPreferences);
        setUpWorkoutSettings();
        setUpAccountSection();
        setUpDataSection();
        // The code as well as the name. Side-loading the same name twice is normal during
        // development, and the code is the only part the phone itself compares when installing.
        binding.version.setText(getString(R.string.settings_version, BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE));

        viewModel.settings().observe(getViewLifecycleOwner(), this::render);
        LiveData<AccountUiState> accountLive = viewModel.accountState();
        if (accountLive != null) {
            accountLive.observe(getViewLifecycleOwner(), this::renderAccount);
        }
        viewModel.feedback().observe(getViewLifecycleOwner(), event -> {
            String message = event == null ? null : event.consume();
            if (message != null && binding != null) {
                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void setUpTheme(UiPreferences preferences) {
        binding.themeGroup.check(buttonFor(preferences.themeMode()));
        binding.themeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            ThemeMode mode = checkedId == R.id.theme_light ? ThemeMode.LIGHT
                    : checkedId == R.id.theme_dark ? ThemeMode.DARK
                    : ThemeMode.SYSTEM;
            if (mode != preferences.themeMode()) {
                preferences.setThemeMode(mode); // recreates the activity with the new theme
            }
        });
    }

    private void setUpUiScale(UiPreferences preferences) {
        binding.uiScaleGroup.check(buttonForScale(preferences.uiScale()));
        binding.uiScaleGroup.setOnCheckedChangeListener((group, checkedId) -> {
            UiScale scale = checkedId == R.id.ui_scale_compact ? UiScale.COMPACT
                    : checkedId == R.id.ui_scale_expanded ? UiScale.EXPANDED
                    : UiScale.DEFAULT;
            if (scale != preferences.uiScale()) {
                preferences.setUiScale(scale);
                if (isAdded()) {
                    requireActivity().recreate();
                }
            }
        });
    }

    private void setUpWorkoutSettings() {
        for (int seconds : REST_SHORTCUTS) {
            Chip chip = new Chip(requireContext());
            chip.setText(getString(R.string.duration_seconds, seconds));
            chip.setOnClickListener(v -> binding.restInput.setText(String.valueOf(seconds)));
            binding.restChips.addView(chip);
        }
        binding.restInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (updatingViews) {
                    return;
                }
                saveRestSeconds(s.toString());
            }
        });
        binding.switchSound.setOnCheckedChangeListener((button, checked) -> {
            if (!updatingViews) {
                viewModel.setRestSoundEnabled(checked);
            }
        });
        binding.switchVibration.setOnCheckedChangeListener((button, checked) -> {
            if (!updatingViews) {
                viewModel.setRestVibrationEnabled(checked);
            }
        });
        binding.switchPrefillPrevious.setOnCheckedChangeListener((button, checked) -> {
            if (!updatingViews) {
                viewModel.setPrefillFromPrevious(checked);
            }
        });
        binding.switchPostSetAdvance.setOnCheckedChangeListener((button, checked) -> {
            if (!updatingViews) {
                viewModel.setPostSetAdvanceFocus(checked);
            }
        });
        binding.switchRoutineReminders.setOnCheckedChangeListener((button, checked) -> {
            if (!updatingViews) {
                viewModel.setRoutineRemindersEnabled(checked);
            }
        });
        binding.unitGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (updatingViews) {
                return;
            }
            WeightUnit unit = checkedId == R.id.unit_lb ? WeightUnit.POUND : WeightUnit.KILOGRAM;
            viewModel.setWeightUnit(unit);
        });
    }

    private void saveRestSeconds(String text) {
        Integer seconds;
        try {
            seconds = NumberInput.parseWholeNumber(text);
        } catch (NumberFormatException e) {
            seconds = null;
        }
        if (seconds == null || seconds > TemplateRules.MAX_REST_SECONDS) {
            // Blank counts as invalid here: an empty field is a moment of typing, not a value.
            binding.restLayout.setError(getString(R.string.settings_rest_invalid, TemplateRules.MAX_REST_SECONDS));
            return;
        }
        binding.restLayout.setError(null);
        viewModel.setDefaultRestSeconds(seconds);
    }

    private void render(AppSettings settings) {
        updatingViews = true;
        // Writes reach the database asynchronously, so an emission for "1" can arrive after the user
        // has already typed "15"; rewriting the field then would erase the digit and move the cursor.
        // While the field has focus the user is the source of truth.
        String rest = String.valueOf(settings.defaultRestSeconds());
        if (!binding.restInput.hasFocus() && !rest.equals(text(binding.restInput.getText()))) {
            binding.restInput.setText(rest);
        }
        binding.switchSound.setChecked(settings.restSoundEnabled());
        binding.switchVibration.setChecked(settings.restVibrationEnabled());
        binding.switchPrefillPrevious.setChecked(settings.prefillFromPrevious());
        binding.switchPostSetAdvance.setChecked(settings.postSetAdvanceFocus());
        binding.switchRoutineReminders.setChecked(settings.routineRemindersEnabled());
        int unitButton = settings.weightUnit() == WeightUnit.POUND ? R.id.unit_lb : R.id.unit_kg;
        if (binding.unitGroup.getCheckedRadioButtonId() != unitButton) {
            binding.unitGroup.check(unitButton);
        }
        updatingViews = false;
    }

    private void setUpAccountSection() {
        binding.btnAccountRegister.setOnClickListener(v -> showRegisterDialog());
        binding.btnAccountLogin.setOnClickListener(v -> showLoginDialog());
        binding.btnAccountGoogle.setOnClickListener(v -> showGoogleLoginDialog());
        binding.btnAccountSyncNow.setOnClickListener(v ->
                viewModel.syncNow(
                        getString(R.string.account_feedback_synced),
                        getString(R.string.account_feedback_auth_expired)));
        binding.btnAccountConflicts.setOnClickListener(v -> showConflictsDialog());
        binding.btnAccountSharedLinks.setOnClickListener(
                v -> SafeNavigation.navigate(this, R.id.action_settings_to_my_shares));
        binding.btnAccountLogout.setOnClickListener(v -> showLogoutDialog());
    }

    private void renderAccount(AccountUiState state) {
        if (binding == null) {
            return;
        }
        binding.accountStatus.setText(state.signedIn
                ? getString(R.string.settings_account_signed_in, state.email)
                : getString(R.string.settings_account_offline));

        String pendingText = getResources().getQuantityString(
                R.plurals.settings_account_pending, state.pendingCount, state.pendingCount);
        if (state.signedIn) {
            String lastSyncText = state.lastSyncAtMs == null
                    ? getString(R.string.settings_account_never_synced)
                    : getString(R.string.settings_account_last_sync, formatTimestamp(state.lastSyncAtMs));
            binding.accountSyncSummary.setText(getString(
                    R.string.settings_account_sync_line, pendingText, lastSyncText));
        } else {
            binding.accountSyncSummary.setText(pendingText);
        }

        int signedOutVis = state.signedIn ? View.GONE : View.VISIBLE;
        int signedInVis = state.signedIn ? View.VISIBLE : View.GONE;
        binding.btnAccountRegister.setVisibility(signedOutVis);
        binding.btnAccountLogin.setVisibility(signedOutVis);
        binding.btnAccountGoogle.setVisibility(signedOutVis);
        binding.btnAccountSyncNow.setVisibility(signedInVis);
        binding.btnAccountSharedLinks.setVisibility(signedInVis);
        binding.btnAccountLogout.setVisibility(signedInVis);

        binding.btnAccountSyncNow.setEnabled(!state.syncing);
        binding.btnAccountSyncNow.setText(state.syncing
                ? R.string.settings_account_syncing
                : R.string.settings_account_sync_now);

        if (state.signedIn && state.unresolvedConflictsCount > 0) {
            binding.btnAccountConflicts.setVisibility(View.VISIBLE);
            binding.btnAccountConflicts.setText(getResources().getQuantityString(
                    R.plurals.settings_account_conflicts,
                    state.unresolvedConflictsCount,
                    state.unresolvedConflictsCount));
        } else {
            binding.btnAccountConflicts.setVisibility(View.GONE);
        }
    }

    private void showRegisterDialog() {
        DialogAccountAuthBinding dialogBinding = DialogAccountAuthBinding.inflate(getLayoutInflater());
        dialogBinding.authServerInput.setText(FlowGymApiClient.DEFAULT_BASE_URL);
        dialogBinding.authDisplayNameLayout.setVisibility(View.VISIBLE);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_account_register)
                .setView(dialogBinding.getRoot())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.settings_account_register, (d, which) -> {
                    String server = text(dialogBinding.authServerInput.getText()).trim();
                    String displayName = text(dialogBinding.authDisplayNameInput.getText()).trim();
                    String email = text(dialogBinding.authEmailInput.getText()).trim();
                    String password = text(dialogBinding.authPasswordInput.getText());
                    if (email.isEmpty() || password.isEmpty()) {
                        showSnackbar(getString(R.string.account_feedback_required_fields));
                        return;
                    }
                    viewModel.register(server, email, password, displayName,
                            getString(R.string.account_feedback_registered));
                })
                .show();
    }

    private void showLoginDialog() {
        DialogAccountAuthBinding dialogBinding = DialogAccountAuthBinding.inflate(getLayoutInflater());
        dialogBinding.authServerInput.setText(FlowGymApiClient.DEFAULT_BASE_URL);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_account_login)
                .setView(dialogBinding.getRoot())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.settings_account_login, (d, which) -> {
                    String server = text(dialogBinding.authServerInput.getText()).trim();
                    String email = text(dialogBinding.authEmailInput.getText()).trim();
                    String password = text(dialogBinding.authPasswordInput.getText());
                    if (email.isEmpty() || password.isEmpty()) {
                        showSnackbar(getString(R.string.account_feedback_required_fields));
                        return;
                    }
                    promptMergeIfNeeded(choice -> viewModel.login(
                            server, email, password, choice,
                            getString(R.string.account_feedback_signed_in)));
                })
                .show();
    }

    private void showGoogleLoginDialog() {
        DialogAccountAuthBinding dialogBinding = DialogAccountAuthBinding.inflate(getLayoutInflater());
        dialogBinding.authServerInput.setText(FlowGymApiClient.DEFAULT_BASE_URL);
        dialogBinding.authEmailLayout.setVisibility(View.GONE);
        dialogBinding.authPasswordLayout.setVisibility(View.GONE);
        dialogBinding.authGoogleTokenLayout.setVisibility(View.VISIBLE);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_account_google)
                .setView(dialogBinding.getRoot())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.settings_account_google, (d, which) -> {
                    String server = text(dialogBinding.authServerInput.getText()).trim();
                    String idToken = text(dialogBinding.authGoogleTokenInput.getText()).trim();
                    if (idToken.isEmpty()) {
                        showSnackbar(getString(R.string.account_feedback_required_fields));
                        return;
                    }
                    promptMergeIfNeeded(choice -> viewModel.loginWithGoogle(
                            server, idToken, choice,
                            getString(R.string.account_feedback_signed_in)));
                })
                .show();
    }

    private void promptMergeIfNeeded(java.util.function.Consumer<MergeChoice> onChoice) {
        viewModel.hasLocalData(hasData -> {
            if (!isAdded()) {
                return;
            }
            if (!hasData) {
                onChoice.accept(MergeChoice.KEEP_SEPARATE_PROFILE);
                return;
            }
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.account_dialog_merge_title)
                    .setMessage(R.string.account_dialog_merge_message)
                    .setPositiveButton(R.string.account_dialog_merge_confirm,
                            (d, w) -> onChoice.accept(MergeChoice.MERGE_LOCAL_DATA))
                    .setNegativeButton(R.string.account_dialog_merge_separate,
                            (d, w) -> onChoice.accept(MergeChoice.KEEP_SEPARATE_PROFILE))
                    .show();
        });
    }

    private void showLogoutDialog() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.account_dialog_logout_title)
                .setMessage(R.string.account_dialog_logout_message)
                .setPositiveButton(R.string.account_dialog_logout_wipe, (d, w) ->
                        viewModel.logout(false, getString(R.string.account_feedback_logged_out)))
                .setNeutralButton(R.string.account_dialog_logout_keep, (d, w) ->
                        viewModel.logout(true, getString(R.string.account_feedback_logged_out)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showConflictsDialog() {
        viewModel.loadUnresolvedConflicts(conflicts -> {
            if (!isAdded()) {
                return;
            }
            if (conflicts.isEmpty()) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.account_dialog_conflicts_title)
                        .setMessage(R.string.account_dialog_conflicts_empty)
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
                return;
            }
            showConflictItemDialog(conflicts, 0);
        });
    }

    private void showConflictItemDialog(List<SyncConflictEntity> conflicts, int index) {
        if (!isAdded() || index >= conflicts.size()) {
            return;
        }
        SyncConflictEntity item = conflicts.get(index);
        String body = item.summary + "\n\n" + item.entityType + " · " + formatTimestamp(item.createdAt);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.account_dialog_conflicts_title)
                .setMessage(body)
                .setNegativeButton(android.R.string.ok, null)
                .setPositiveButton(R.string.account_dialog_conflict_resolve, (d, w) ->
                        viewModel.resolveConflict(item.id, () -> {
                            if (index + 1 < conflicts.size()) {
                                showConflictItemDialog(conflicts, index + 1);
                            }
                        }))
                .show();
    }

    private void setUpDataSection() {
        binding.btnExportJson.setOnClickListener(v ->
                exportJsonLauncher.launch(viewModel.suggestedJsonFilename()));
        binding.btnExportCsv.setOnClickListener(v ->
                exportCsvLauncher.launch(viewModel.suggestedCsvFilename()));
        binding.btnExportBodyCsv.setOnClickListener(v ->
                exportBodyCsvLauncher.launch(viewModel.suggestedBodyCsvFilename()));
        binding.btnImportJson.setOnClickListener(v ->
                importJsonLauncher.launch(new String[]{"application/json", "*/*"}));
    }

    private void onJsonDestinationPicked(@Nullable Uri uri) {
        if (uri == null || !isAdded()) {
            return;
        }
        ContentResolver resolver = requireContext().getContentResolver();
        viewModel.exportJson(
                () -> resolver.openOutputStream(uri),
                this::formatJsonExportFeedback,
                getString(R.string.settings_export_error));
    }

    private void onCsvDestinationPicked(@Nullable Uri uri) {
        if (uri == null || !isAdded()) {
            return;
        }
        ContentResolver resolver = requireContext().getContentResolver();
        viewModel.exportCsv(
                () -> resolver.openOutputStream(uri),
                this::formatCsvExportFeedback,
                getString(R.string.settings_export_error));
    }

    private void onBodyCsvDestinationPicked(@Nullable Uri uri) {
        if (uri == null || !isAdded()) {
            return;
        }
        ContentResolver resolver = requireContext().getContentResolver();
        viewModel.exportBodyMeasurementsCsv(
                () -> resolver.openOutputStream(uri),
                this::formatBodyCsvExportFeedback,
                getString(R.string.settings_export_error));
    }

    private String formatJsonExportFeedback(Summary summary) {
        if (!isAdded()) {
            return "";
        }
        int sessions = summary.completedSessionsCount();
        if (sessions == 0) {
            return getString(R.string.settings_export_json_empty_success);
        }
        String countText = getResources().getQuantityString(
                R.plurals.settings_export_sessions_count, sessions, sessions);
        return getString(R.string.settings_export_json_success, countText);
    }

    private String formatCsvExportFeedback(Summary summary) {
        if (!isAdded()) {
            return "";
        }
        int sessions = summary.completedSessionsCount();
        if (sessions == 0) {
            return getString(R.string.settings_export_csv_empty_success);
        }
        String countText = getResources().getQuantityString(
                R.plurals.settings_export_sessions_count, sessions, sessions);
        return getString(R.string.settings_export_csv_success, countText);
    }

    private String formatBodyCsvExportFeedback(Summary summary) {
        if (!isAdded()) {
            return "";
        }
        int count = summary.bodyMeasurementsCount();
        if (count == 0) {
            return getString(R.string.settings_export_body_csv_empty_success);
        }
        String countText = getResources().getQuantityString(
                R.plurals.settings_export_measurements_count, count, count);
        return getString(R.string.settings_export_body_csv_success, countText);
    }

    private void onJsonBackupPicked(@Nullable Uri uri) {
        if (uri == null || !isAdded()) {
            return;
        }
        ContentResolver resolver = requireContext().getContentResolver();
        viewModel.inspectJsonBackup(
                () -> resolver.openInputStream(uri),
                this::showImportPreviewDialog,
                err -> showSnackbar(formatImportError(err)));
    }

    private void showImportPreviewDialog(UserDataExport backup) {
        if (!isAdded()) {
            return;
        }
        Summary summary = backup.summary();
        String message = getString(
                R.string.settings_import_preview_message,
                backup.exportedOnLocalDate(),
                summary.templatesCount(),
                summary.completedSessionsCount(),
                summary.bodyMeasurementsCount(),
                summary.routinesCount(),
                summary.customExercisesCount());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_import_preview_title)
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.settings_import_confirm_action, (d, w) ->
                        viewModel.importJsonBackup(
                                backup,
                                this::formatImportFeedback,
                                getString(R.string.settings_import_error_generic)))
                .show();
    }

    private String formatImportFeedback(BackupImportReport report) {
        if (!isAdded()) {
            return "";
        }
        return formatImportFeedback(getResources(), report);
    }

    static String formatImportFeedback(android.content.res.Resources resources, BackupImportReport report) {
        int imported = report.totalImported();
        int existing = report.skippedExisting();
        int unresolved = report.skippedUnresolved();
        if (imported == 0) {
            if (existing > 0 && unresolved > 0) {
                String unresolvedText = resources.getQuantityString(
                        R.plurals.settings_import_unresolved_count, unresolved, unresolved);
                return resources.getString(
                        R.string.settings_import_none_new_existing_and_unresolved, existing, unresolvedText);
            }
            if (existing > 0) {
                return resources.getString(R.string.settings_import_none_new, existing);
            }
            if (unresolved > 0) {
                String unresolvedText = resources.getQuantityString(
                        R.plurals.settings_import_unresolved_count, unresolved, unresolved);
                return resources.getString(R.string.settings_import_none_new_with_unresolved, unresolvedText);
            }
            return resources.getString(R.string.settings_import_empty);
        }
        String countText = resources.getQuantityString(
                R.plurals.settings_import_count, imported, imported);
        if (unresolved > 0) {
            String unresolvedText = resources.getQuantityString(
                    R.plurals.settings_import_unresolved_count, unresolved, unresolved);
            return resources.getString(R.string.settings_import_success_with_skipped, countText, unresolvedText);
        }
        return resources.getString(R.string.settings_import_success, countText);
    }

    private String formatImportError(Throwable err) {
        if (!isAdded()) {
            return "";
        }
        if (err instanceof BackupParseException parseEx) {
            return switch (parseEx.reason()) {
                case FILE_TOO_LARGE -> getString(R.string.settings_import_error_too_large);
                case UNSUPPORTED_SCHEMA -> getString(R.string.settings_import_error_unsupported);
                case INVALID_JSON, MISSING_REQUIRED_FIELD, INVALID_VALUE ->
                        getString(R.string.settings_import_error_invalid);
            };
        }
        return getString(R.string.settings_import_error_generic);
    }

    private void showSnackbar(String message) {
        if (binding != null) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    private static String formatTimestamp(long epochMs) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault());
        return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDateTime().format(fmt);
    }

    private static String text(@Nullable CharSequence value) {
        return value == null ? "" : value.toString();
    }

    private static int buttonFor(ThemeMode mode) {
        return switch (mode) {
            case LIGHT -> R.id.theme_light;
            case DARK -> R.id.theme_dark;
            case SYSTEM -> R.id.theme_system;
        };
    }

    private static int buttonForScale(UiScale scale) {
        return switch (scale) {
            case COMPACT -> R.id.ui_scale_compact;
            case EXPANDED -> R.id.ui_scale_expanded;
            case DEFAULT -> R.id.ui_scale_default;
        };
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
