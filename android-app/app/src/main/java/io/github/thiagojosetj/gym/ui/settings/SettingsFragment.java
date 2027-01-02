package io.github.thiagojosetj.gym.ui.settings;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.chip.Chip;
import com.google.android.material.snackbar.Snackbar;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences.ThemeMode;
import io.github.thiagojosetj.gym.databinding.FragmentSettingsBinding;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.domain.template.TemplateRules;
import io.github.thiagojosetj.gym.service.RestCompletionNotification;
import io.github.thiagojosetj.gym.ui.MainActivity;
import io.github.thiagojosetj.gym.ui.common.NumberInput;
import io.github.thiagojosetj.gym.ui.common.SafeNavigation;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Preferences. The theme belongs to this device (SharedPreferences); the workout values belong to the
 * account and live in the database, so they will follow the user to another phone (docs/DATABASE.md).
 */
public class SettingsFragment extends Fragment {

    private static final Uri RELEASE_APK = Uri.parse(
            "https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk");
    private static final String STATE_EDITING_REST = "editing_rest";
    private static final int[] REST_SHORTCUTS = {60, 90, 120, 180};

    private FragmentSettingsBinding binding;
    private SettingsViewModel viewModel;
    /** True while fields are filled from the stored settings, so watchers don't write them back. */
    private boolean updatingViews;
    private boolean editedRestInThisView;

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
                () -> new SettingsViewModel(app.settings))).get(SettingsViewModel.class);

        // The code as well as the name. Side-loading the same name twice is normal during
        // development, and the code is the only part the phone itself compares when installing.
        binding.openBackup.setOnClickListener(v -> SafeNavigation.navigate(this, R.id.action_settings_to_backup));
        binding.openUpdates.setOnClickListener(v -> SafeNavigation.navigate(this, R.id.action_settings_to_updates));
        binding.version.setText(getString(R.string.settings_version, BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE));

        binding.updateHint.setText(BuildConfig.DEBUG ? R.string.update_debug_hint : R.string.update_release_hint);
        binding.openRelease.setOnClickListener(v -> {
            // Browser fallback. No extras, identifiers or file grants.
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, RELEASE_APK));
            } catch (ActivityNotFoundException | SecurityException unavailable) {
                android.widget.Toast.makeText(requireContext(), R.string.update_no_browser,
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });

        viewModel.settings().observe(getViewLifecycleOwner(), this::render);
        for (SettingsViewModel.Field field : SettingsViewModel.Field.values()) {
            viewModel.failures(field).observe(getViewLifecycleOwner(), event -> {
                SettingsViewModel.Failure failure = event == null ? null : event.consume();
                if (failure != null) {
                    restore(failure);
                    Snackbar.make(binding.getRoot(), R.string.settings_save_failed, Snackbar.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // The view is absent while Backup is the destination. Keep an in-progress edit only
        // when recreating Settings itself. Android already saves the text and cursor.
        outState.putBoolean(STATE_EDITING_REST, binding != null && editedRestInThisView
                && binding.restInput.hasFocus());
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        // Restoring saved Android controls isn't a user edit. In particular, returning from
        // Backup can mean those controls were saved for a completely different local account.
        UiPreferences preferences = ViewModelFactories.container(this).uiPreferences;
        setUpTheme(preferences);
        setUpInterfaceSize(preferences);
        editedRestInThisView = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_EDITING_REST);
        setUpWorkoutSettings();
        setUpRestNotification(preferences);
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

    private void setUpRestNotification(UiPreferences preferences) {
        binding.switchRestNotification.setChecked(preferences.restNotificationEnabled());
        binding.switchRestNotification.setOnCheckedChangeListener((button, enabled) -> {
            preferences.setRestNotificationEnabled(enabled);
            if (enabled) {
                ((MainActivity) requireActivity()).requestRestNotifications();
            } else {
                RestCompletionNotification.cancel(requireContext());
            }
            updateRestNotificationStatus(preferences);
        });
        binding.restNotificationPermission.setOnClickListener(v ->
                ((MainActivity) requireActivity()).requestRestNotifications());
        updateRestNotificationStatus(preferences);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            updateRestNotificationStatus(ViewModelFactories.container(this).uiPreferences);
        }
    }

    private void updateRestNotificationStatus(UiPreferences preferences) {
        boolean blocked = preferences.restNotificationEnabled()
                && !RestCompletionNotification.notificationsAllowed(requireContext());
        binding.restNotificationPermission.setVisibility(blocked ? View.VISIBLE : View.GONE);
    }

    private void setUpInterfaceSize(UiPreferences preferences) {
        binding.sizeGroup.check(switch (preferences.interfaceSize()) {
            case COMPACT -> R.id.size_compact;
            case LARGE -> R.id.size_large;
            default -> R.id.size_standard;
        });
        binding.sizeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            UiPreferences.InterfaceSize size = checkedId == R.id.size_compact
                    ? UiPreferences.InterfaceSize.COMPACT : checkedId == R.id.size_large
                    ? UiPreferences.InterfaceSize.LARGE : UiPreferences.InterfaceSize.STANDARD;
            if (size != preferences.interfaceSize()) {
                preferences.setInterfaceSize(size);
                requireActivity().recreate();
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
        // After recreation Android can restore focus after the first Room value is delivered.
        // An actual loss of focus ends the edit, an early hasFocus() query cannot tell us that.
        binding.restInput.setOnFocusChangeListener((v, focused) -> {
            if (!focused) editedRestInThisView = false;
        });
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
                editedRestInThisView = binding.restInput.hasFocus();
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
            viewModel.invalidRestDraft();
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
        // Only typing in this view wins over the database. Android can restore focus and an
        // error message from an earlier view even when the account has just been replaced.
        String rest = String.valueOf(settings.defaultRestSeconds());
        if (!editedRestInThisView) {
            binding.restLayout.setError(null);
            if (!rest.equals(text(binding.restInput.getText()))) binding.restInput.setText(rest);
        }
        binding.switchSound.setChecked(settings.restSoundEnabled());
        binding.switchVibration.setChecked(settings.restVibrationEnabled());
        binding.switchPrefillPrevious.setChecked(settings.prefillFromPrevious());
        int unitButton = settings.weightUnit() == WeightUnit.POUND ? R.id.unit_lb : R.id.unit_kg;
        if (binding.unitGroup.getCheckedRadioButtonId() != unitButton) {
            binding.unitGroup.check(unitButton);
        }
        updatingViews = false;
    }

    private void restore(SettingsViewModel.Failure failure) {
        AppSettings stored = failure.stored();
        if (stored == null) return;
        // Restore only the failed control. Other controls may have writes in flight.
        updatingViews = true;
        switch (failure.field()) {
            case REST -> {
                editedRestInThisView = false;
                binding.restLayout.setError(null);
                binding.restInput.setText(String.valueOf(stored.defaultRestSeconds()));
            }
            case SOUND -> binding.switchSound.setChecked(stored.restSoundEnabled());
            case VIBRATION -> binding.switchVibration.setChecked(stored.restVibrationEnabled());
            case PREFILL -> binding.switchPrefillPrevious.setChecked(stored.prefillFromPrevious());
            case UNIT -> binding.unitGroup.check(stored.weightUnit() == WeightUnit.POUND
                    ? R.id.unit_lb : R.id.unit_kg);
        }
        updatingViews = false;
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

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
