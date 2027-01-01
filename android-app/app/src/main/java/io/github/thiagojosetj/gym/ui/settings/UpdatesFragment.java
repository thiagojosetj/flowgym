package io.github.thiagojosetj.gym.ui.settings;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.databinding.FragmentUpdatesBinding;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;
import io.github.thiagojosetj.gym.update.UpdateInstaller;
import io.github.thiagojosetj.gym.update.UpdatePreferences;
import io.github.thiagojosetj.gym.update.UpdateRelease;

/** Opening this screen reads only local state. Checking and automatic updates are separate choices. */
public final class UpdatesFragment extends Fragment {
    private FragmentUpdatesBinding binding;
    private UpdatesViewModel model;
    private AlertDialog dialog;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> {
        if (binding != null && UpdateInstaller.RESULT_KEY.equals(key)) render();
    };

    @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                                       @Nullable Bundle savedState) {
        binding = FragmentUpdatesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedState) {
        GymApplication app = (GymApplication) requireContext().getApplicationContext();
        model = new ViewModelProvider(this, ViewModelFactories.of(UpdatesViewModel.class,
                () -> new UpdatesViewModel(BuildConfig.VERSION_CODE, new ManualUpdate(app))))
                .get(UpdatesViewModel.class);
        binding.updateVersion.setText(getString(R.string.settings_version, BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE));
        binding.updateCheck.setOnClickListener(v -> model.check());
        binding.updateInstall.setOnClickListener(v -> {
            if (BuildConfig.DEBUG || UpdateInstaller.isInstalling(requireContext())) return;
            if (!UpdatePreferences.installAllowed(requireContext())) explainPermission();
            else model.install(requireActivity());
        });
        binding.updatePermission.setOnClickListener(v -> openPermissions());
        binding.updateAutomatic.setOnClickListener(v -> automaticChanged());
        model.state().observe(getViewLifecycleOwner(), state -> render());
    }

    @Override public void onStart() {
        super.onStart();
        UpdateInstaller.resultStore(requireContext()).registerOnSharedPreferenceChangeListener(listener);
    }

    @Override public void onResume() {
        super.onResume();
        UpdatePreferences.reconcile(requireContext());
        render();
    }

    @Override public void onStop() {
        UpdateInstaller.resultStore(requireContext()).unregisterOnSharedPreferenceChangeListener(listener);
        super.onStop();
    }

    @Override public void onDestroyView() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
        binding = null;
        super.onDestroyView();
    }

    private void render() {
        UpdatesViewModel.State state = model.state().getValue();
        if (binding == null || state == null) return;
        UpdateInstaller.Result result = UpdateInstaller.lastResult(requireContext());
        boolean installing = result == UpdateInstaller.Result.INSTALLING;
        boolean busy = state.busy() || installing;
        binding.updateProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.updateCheck.setEnabled(!busy);
        binding.updateInstall.setVisibility(!busy && state.release() != null && !BuildConfig.DEBUG
                ? View.VISIBLE : View.GONE);
        String status = switch (state.phase()) {
            case IDLE, SUBMITTED -> null;
            case CHECKING -> getString(R.string.update_checking);
            case CURRENT -> getString(R.string.update_current);
            case AVAILABLE -> available(state.release());
            case CHECK_FAILED -> getString(R.string.update_check_failed);
            case DOWNLOADING -> getString(R.string.update_download_progress);
            case ACTIVE_WORKOUT -> getString(R.string.update_active_workout);
            case INSTALL_FAILED -> getString(R.string.update_install_failed);
        };
        binding.updateStatus.setText(status);
        binding.updateStatus.setVisibility(status == null ? View.GONE : View.VISIBLE);
        int message = switch (result) {
            case NONE -> 0;
            case INSTALLING -> R.string.update_submitted;
            case CONFIRMATION_REQUIRED -> R.string.update_confirmation;
            case INSTALLED -> R.string.update_installed;
            case FAILED -> R.string.update_install_failed;
        };
        boolean showResult = installing || (status == null && message != 0);
        binding.updateInstallStatus.setVisibility(showResult ? View.VISIBLE : View.GONE);
        if (showResult) binding.updateInstallStatus.setText(message);
        boolean supported = UpdatePreferences.supported(requireContext());
        binding.updateAutomatic.setEnabled(supported);
        binding.updateAutomatic.setChecked(UpdatePreferences.isAutomatic(requireContext()));
        binding.updateAutomaticInfo.setText(BuildConfig.DEBUG ? R.string.update_debug_hint
                : supported ? R.string.update_automatic_info : R.string.update_manual_only);
        binding.updatePermission.setVisibility(BuildConfig.DEBUG ? View.GONE : View.VISIBLE);
    }

    private String available(@Nullable UpdateRelease release) {
        if (release == null) return getString(R.string.update_check_failed);
        return getString(R.string.update_available, release.version(), release.code(),
                Formatter.formatFileSize(requireContext(), release.size()));
    }

    private void automaticChanged() {
        boolean enable = binding.updateAutomatic.isChecked();
        render(); // Only confirmed, persisted consent may leave the switch on.
        if (!enable) {
            saveAutomatic(false);
        } else if (!UpdatePreferences.installAllowed(requireContext())) {
            explainPermission();
        } else {
            dialog = new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.update_confirm_title)
                    .setMessage(R.string.update_confirm_info)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.update_confirm, (d, which) -> saveAutomatic(true)).show();
        }
    }

    private void saveAutomatic(boolean enabled) {
        if (binding == null) return;
        if (!UpdatePreferences.setAutomatic(requireContext(), enabled)) {
            Snackbar.make(binding.getRoot(), R.string.update_save_failed, Snackbar.LENGTH_LONG).show();
        }
        render();
    }

    private void explainPermission() {
        dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.update_permission_title)
                .setMessage(R.string.update_permission_info)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.update_permission_open, (d, which) -> openPermissions()).show();
    }

    private void openPermissions() {
        if (binding == null || BuildConfig.DEBUG) return;
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.fromParts("package", requireContext().getPackageName(), null)));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Snackbar.make(binding.getRoot(), R.string.update_permission_failed, Snackbar.LENGTH_LONG).show();
        }
    }
}
