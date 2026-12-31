package io.github.thiagojosetj.gym.data.repository;

import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.dao.UserSettingDao;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.domain.template.TemplateRules;

/**
 * Account-level preferences stored as key/value rows (docs/DATABASE.md). Unknown or corrupt values
 * fall back to the defaults instead of crashing: a bad row must never lock the user out of the app.
 */
public final class SettingsRepository {

    private static final String TAG = "SettingsRepository";

    private final UserSettingDao dao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;

    public SettingsRepository(UserSettingDao dao, UserRepository users, AppExecutors executors, Clock clock) {
        this.dao = dao;
        this.users = users;
        this.executors = executors;
        this.clock = clock;
    }

    public LiveData<AppSettings> observeSettings() {
        return Transformations.map(dao.observeCurrentUser(), SettingsRepository::toSettings);
    }

    /** Reads the current values; used when a background operation needs them (e.g. template defaults). */
    public void loadSettings(Consumer<AppSettings> onResult, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> toSettings(dao.findCurrentUser()), onResult, onError);
    }

    public void setDefaultRestSeconds(int seconds) {
        setDefaultRestSeconds(seconds, this::saveFailed);
    }

    public void setDefaultRestSeconds(int seconds, Consumer<Throwable> onError) {
        if (seconds < 0 || seconds > TemplateRules.MAX_REST_SECONDS) {
            onError.accept(new IllegalArgumentException("Invalid rest duration"));
            return;
        }
        put(UserSettingEntity.KEY_REST_DEFAULT_SECONDS, Integer.toString(seconds), onError);
    }

    public void setRestSoundEnabled(boolean enabled) {
        setRestSoundEnabled(enabled, this::saveFailed);
    }

    public void setRestSoundEnabled(boolean enabled, Consumer<Throwable> onError) {
        put(UserSettingEntity.KEY_REST_SOUND, Boolean.toString(enabled), onError);
    }

    public void setRestVibrationEnabled(boolean enabled) {
        setRestVibrationEnabled(enabled, this::saveFailed);
    }

    public void setRestVibrationEnabled(boolean enabled, Consumer<Throwable> onError) {
        put(UserSettingEntity.KEY_REST_VIBRATION, Boolean.toString(enabled), onError);
    }

    public void setWeightUnit(WeightUnit unit) {
        setWeightUnit(unit, this::saveFailed);
    }

    public void setWeightUnit(WeightUnit unit, Consumer<Throwable> onError) {
        if (unit == null) {
            onError.accept(new IllegalArgumentException("weightUnit is required"));
            return;
        }
        put(UserSettingEntity.KEY_WEIGHT_UNIT, unit.name(), onError);
    }

    public void setPrefillFromPrevious(boolean enabled) {
        setPrefillFromPrevious(enabled, this::saveFailed);
    }

    public void setPrefillFromPrevious(boolean enabled, Consumer<Throwable> onError) {
        put(UserSettingEntity.KEY_PREFILL_FROM_PREVIOUS, Boolean.toString(enabled), onError);
    }

    private void put(String key, String value, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            dao.upsert(new UserSettingEntity(users.requireCurrentUserId(), key, value, clock.millis()));
            return null;
        }, ignored -> { }, onError);
    }

    private void saveFailed(Throwable ignored) {
        Log.w(TAG, "Could not save setting");
    }

    /** Pure mapping; runs on the disk executor (loadSettings) and on the main thread (observeSettings). */
    static AppSettings toSettings(List<UserSettingEntity> rows) {
        AppSettings settings = AppSettings.standard();
        for (UserSettingEntity row : rows) {
            try {
                switch (row.key) {
                    case UserSettingEntity.KEY_REST_DEFAULT_SECONDS ->
                            settings = settings.withDefaultRestSeconds(Integer.parseInt(row.value));
                    case UserSettingEntity.KEY_REST_SOUND ->
                            settings = settings.withRestSoundEnabled(parseStrictBoolean(row.value));
                    case UserSettingEntity.KEY_REST_VIBRATION ->
                            settings = settings.withRestVibrationEnabled(parseStrictBoolean(row.value));
                    case UserSettingEntity.KEY_WEIGHT_UNIT ->
                            settings = settings.withWeightUnit(parseWeightUnit(row.value));
                    case UserSettingEntity.KEY_PREFILL_FROM_PREVIOUS ->
                            settings = settings.withPrefillFromPrevious(parseStrictBoolean(row.value));
                    default -> {
                        // A key written by a newer version: ignore it, do not lose it.
                    }
                }
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Ignoring invalid value for setting " + row.key);
            }
        }
        return settings;
    }

    private static WeightUnit parseWeightUnit(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("null weight unit");
        }
        return WeightUnit.valueOf(raw);
    }

    /**
     * Boolean.parseBoolean("maybe") silently returns false, which would turn off a factory-on
     * setting on a corrupt row instead of falling back to the default.
     */
    private static boolean parseStrictBoolean(String raw) {
        if ("true".equals(raw)) {
            return true;
        }
        if ("false".equals(raw)) {
            return false;
        }
        throw new IllegalArgumentException("Invalid boolean setting value");
    }
}
