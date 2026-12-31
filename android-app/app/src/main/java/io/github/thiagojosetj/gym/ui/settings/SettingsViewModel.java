package io.github.thiagojosetj.gym.ui.settings;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.EnumMap;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;

/** Account-level settings. Writes go straight to the repository; the screen re-renders from LiveData. */
public final class SettingsViewModel extends ViewModel {

    public enum Field { REST, SOUND, VIBRATION, UNIT, PREFILL }
    public record Failure(Field field, AppSettings stored) {}

    private final SettingsRepository repository;
    private final LiveData<AppSettings> settings;
    // Each control can fail independently while the view is stopped. LiveData retains
    // only its latest value, so a unit failure must not replace a pending rest rollback.
    private final EnumMap<Field, MutableLiveData<Event<Failure>>> failures = new EnumMap<>(Field.class);
    private final long[] versions = new long[Field.values().length];

    public SettingsViewModel(SettingsRepository repository) {
        for (Field field : Field.values()) failures.put(field, new MutableLiveData<>());
        this.repository = repository;
        this.settings = repository.observeSettings();
    }

    public LiveData<AppSettings> settings() {
        return settings;
    }

    public LiveData<Event<Failure>> failures(Field field) {
        return failures.get(field);
    }

    private long begin(Field field) {
        failures.get(field).setValue(null);
        return ++versions[field.ordinal()];
    }

    private void failed(Field field, long version) {
        if (versions[field.ordinal()] != version) return;
        // Read the actual value even when Room did not invalidate after a failed write.
        repository.loadSettings(stored -> report(field, version, stored),
                error -> report(field, version, settings.getValue()));
    }

    private void report(Field field, long version, AppSettings stored) {
        if (versions[field.ordinal()] == version) {
            failures.get(field).setValue(new Event<>(new Failure(field, stored)));
        }
    }

    /** Invalid edits are still newer than the write whose callback may be arriving. */
    void invalidRestDraft() {
        begin(Field.REST);
    }

    public void setDefaultRestSeconds(int seconds) {
        long version = begin(Field.REST);
        repository.setDefaultRestSeconds(seconds, error -> failed(Field.REST, version));
    }

    public void setRestSoundEnabled(boolean enabled) {
        long version = begin(Field.SOUND);
        repository.setRestSoundEnabled(enabled, error -> failed(Field.SOUND, version));
    }

    public void setRestVibrationEnabled(boolean enabled) {
        long version = begin(Field.VIBRATION);
        repository.setRestVibrationEnabled(enabled, error -> failed(Field.VIBRATION, version));
    }

    public void setWeightUnit(WeightUnit unit) {
        long version = begin(Field.UNIT);
        repository.setWeightUnit(unit, error -> failed(Field.UNIT, version));
    }

    public void setPrefillFromPrevious(boolean enabled) {
        long version = begin(Field.PREFILL);
        repository.setPrefillFromPrevious(enabled, error -> failed(Field.PREFILL, version));
    }
}
