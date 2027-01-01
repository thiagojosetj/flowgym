package io.github.thiagojosetj.gym.ui.settings;

import android.app.Activity;

import java.io.File;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;

import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.update.UpdateClient;
import io.github.thiagojosetj.gym.update.UpdateInstaller;
import io.github.thiagojosetj.gym.update.UpdatePreferences;
import io.github.thiagojosetj.gym.update.UpdateRelease;

/** The HTTP client has no Context. Only the installer needs the activity that requested the APK. */
final class ManualUpdate implements UpdatesViewModel.Source {
    private final GymApplication app;
    private final UpdateClient client = new UpdateClient();

    ManualUpdate(GymApplication app) {
        this.app = app;
    }

    @Override public UpdateRelease latest() throws IOException {
        return client.latest();
    }

    @Override public boolean submit(WeakReference<Activity> caller, UpdateRelease release) throws IOException {
        if (BuildConfig.DEBUG || !UpdatePreferences.installAllowed(app) || UpdateInstaller.isInstalling(app)) {
            throw new IOException();
        }
        if (activeWorkout()) return false;
        File apk = client.download(app.getCacheDir(), release);
        try {
            Activity activity = caller.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()
                    || Thread.currentThread().isInterrupted()) throw new IOException();
            if (activeWorkout()) return false;
            UpdateInstaller.install(activity, apk, release, false);
            return true;
        } finally {
            // PackageInstaller has its own copy. Never leave an installer in shared storage.
            try {
                Files.deleteIfExists(apk.toPath());
            } catch (IOException ignored) {
                // The OS can reclaim a private cache file. A submitted session is still valid.
            }
        }
    }

    private boolean activeWorkout() {
        return app.container().activeSessions.hasWorkoutForUpdate();
    }
}
