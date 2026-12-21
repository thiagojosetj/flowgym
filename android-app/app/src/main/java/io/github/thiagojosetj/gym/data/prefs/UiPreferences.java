package io.github.thiagojosetj.gym.data.prefs;

import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * Preferences that belong to THIS device and are never synced (docs/DATABASE.md: theme and
 * interface size differ per device). Preferences that follow the account (unit, default rest)
 * will live in the user_setting table instead.
 */
public final class UiPreferences {

    public enum InterfaceSize { COMPACT, STANDARD, LARGE }

    public enum ThemeMode {
        SYSTEM(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
        LIGHT(AppCompatDelegate.MODE_NIGHT_NO),
        DARK(AppCompatDelegate.MODE_NIGHT_YES);

        @AppCompatDelegate.NightMode
        private final int nightMode;

        ThemeMode(@AppCompatDelegate.NightMode int nightMode) {
            this.nightMode = nightMode;
        }

        @AppCompatDelegate.NightMode
        public int nightMode() {
            return nightMode;
        }
    }

    public static final String FILE_NAME = "ui_prefs";
    private static final String KEY_THEME = "theme_mode";
    private static final String KEY_REST_NOTIFICATION = "rest_completion_notification";
    private static final String KEY_INTERFACE_SIZE = "interface_size";

    private final SharedPreferences preferences;

    public UiPreferences(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    public InterfaceSize interfaceSize() {
        String value = preferences.getString(KEY_INTERFACE_SIZE, InterfaceSize.STANDARD.name());
        try {
            return InterfaceSize.valueOf(value);
        } catch (IllegalArgumentException e) {
            return InterfaceSize.STANDARD;
        }
    }

    public void setInterfaceSize(InterfaceSize size) {
        preferences.edit().putString(KEY_INTERFACE_SIZE, size.name()).apply();
    }

    public ThemeMode themeMode() {
        String stored = preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name());
        try {
            return ThemeMode.valueOf(stored);
        } catch (IllegalArgumentException e) {
            return ThemeMode.SYSTEM;
        }
    }

    /** Persists and applies immediately (the activity is recreated with the new theme). */
    public void setThemeMode(ThemeMode mode) {
        preferences.edit().putString(KEY_THEME, mode.name()).apply();
        AppCompatDelegate.setDefaultNightMode(mode.nightMode());
    }

    public boolean restNotificationEnabled() {
        return preferences.getBoolean(KEY_REST_NOTIFICATION, false);
    }

    public void setRestNotificationEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_REST_NOTIFICATION, enabled).apply();
    }
}
