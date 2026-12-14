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
        if (seconds < 0 || seconds > TemplateRules.MAX_REST_SECONDS) {
            throw new IllegalArgumentException("defaultRestSeconds out of range: " + seconds);
        }
        put(UserSettingEntity.KEY_REST_DEFAULT_SECONDS, Integer.toString(seconds));
    }

    public void setRestSoundEnabled(boolean enabled) {
        put(UserSettingEntity.KEY_REST_SOUND, Boolean.toString(enabled));
    }

    public void setRestVibrationEnabled(boolean enabled) {
        put(UserSettingEntity.KEY_REST_VIBRATION, Boolean.toString(enabled));
    }

    public void setWeightUnit(WeightUnit unit) {
        if (unit == null) {
            throw new IllegalArgumentException("weightUnit is required");
        }
        put(UserSettingEntity.KEY_WEIGHT_UNIT, unit.name());
    }

    public void setPrefillFromPrevious(boolean enabled) {
        put(UserSettingEntity.KEY_PREFILL_FROM_PREVIOUS, Boolean.toString(enabled));
    }

    public void setPostSetAdvanceFocus(boolean enabled) {
        put(UserSettingEntity.KEY_POST_SET_ADVANCE_FOCUS, Boolean.toString(enabled));
    }

    public void setRoutineRemindersEnabled(boolean enabled) {
        put(UserSettingEntity.KEY_ROUTINE_REMINDERS_ENABLED, Boolean.toString(enabled));
    }

    private void put(String key, String value) {
        executors.diskIO().execute(() -> {
            try {
                dao.upsert(new UserSettingEntity(users.requireCurrentUserId(), key, value, clock.millis()));
            } catch (RuntimeException e) {
                // Only the key is logged: values are never private, but keep the habit (§49).
                Log.e(TAG, "Could not save setting " + key, e);
            }
        });
    }

    /** Pure mapping; runs on the disk executor (loadSettings) and on the main thread (observeSettings). */
    public static AppSettings toSettings(List<UserSettingEntity> rows) {
        AppSettings settings = AppSettings.standard();
        for (UserSettingEntity row : rows) {
            if (row == null || row.key == null) {
                continue;
            }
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
                    case UserSettingEntity.KEY_POST_SET_ADVANCE_FOCUS ->
                            settings = settings.withPostSetAdvanceFocus(parseStrictBoolean(row.value));
                    case UserSettingEntity.KEY_ROUTINE_REMINDERS_ENABLED ->
                            settings = settings.withRoutineRemindersEnabled(parseStrictBoolean(row.value));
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
