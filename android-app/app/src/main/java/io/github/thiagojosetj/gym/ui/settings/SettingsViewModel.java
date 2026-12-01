package io.github.thiagojosetj.gym.ui.settings;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;

/** Account-level settings. Writes go straight to the repository; the screen re-renders from LiveData. */
public final class SettingsViewModel extends ViewModel {

    private final SettingsRepository repository;
    @Nullable
    private final RoutineReminderScheduler routineReminders;
    private final LiveData<AppSettings> settings;

    public SettingsViewModel(SettingsRepository repository) {
        this(repository, null);
    }

    public SettingsViewModel(SettingsRepository repository,
                             @Nullable RoutineReminderScheduler routineReminders) {
        this.repository = repository;
        this.routineReminders = routineReminders;
        this.settings = repository.observeSettings();
    }

    public LiveData<AppSettings> settings() {
        return settings;
    }

    public void setDefaultRestSeconds(int seconds) {
        repository.setDefaultRestSeconds(seconds);
    }

    public void setRestSoundEnabled(boolean enabled) {
        repository.setRestSoundEnabled(enabled);
    }

    public void setRestVibrationEnabled(boolean enabled) {
        repository.setRestVibrationEnabled(enabled);
    }

    public void setWeightUnit(WeightUnit unit) {
        repository.setWeightUnit(unit);
    }

    public void setPrefillFromPrevious(boolean enabled) {
        repository.setPrefillFromPrevious(enabled);
    }

    public void setPostSetAdvanceFocus(boolean enabled) {
        repository.setPostSetAdvanceFocus(enabled);
    }

    public void setRoutineRemindersEnabled(boolean enabled) {
        repository.setRoutineRemindersEnabled(enabled);
        if (routineReminders != null) {
            routineReminders.refreshAsync();
        }
    }
}
