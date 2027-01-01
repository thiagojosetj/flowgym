package io.github.thiagojosetj.gym.update;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageInstaller.SessionParams;
import android.net.Uri;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresPermission;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.GymApplication;

/** One installation at a time. Persist the attempt before Android can replace our process. */
public final class UpdateInstaller {
    public enum Result { NONE, INSTALLING, CONFIRMATION_REQUIRED, INSTALLED, FAILED }

    public static final String RESULT_KEY = "result";
    static final String ACTION = ApkChecks.PACKAGE + ".INSTALL_RESULT";
    static final String SESSION = "session";
    static final String ATTEMPT = "attempt";
    static final String AUTOMATIC = "automatic";
    static final String CODE = "code";
    private static final AtomicBoolean preparing = new AtomicBoolean();
    private static volatile WeakReference<Activity> requester = new WeakReference<>(null);

    private UpdateInstaller() {}

    public static SharedPreferences resultStore(Context context) {
        return context.getSharedPreferences("update_install", Context.MODE_PRIVATE);
    }

    /** Reconcile an interrupted callback after Android has replaced or expired the session. */
    public static synchronized Result lastResult(Context context) {
        return recover(context, resultStore(context).getAll());
    }

    // Only a confirmed handoff may suppress a retry for this specific version.
    static synchronized boolean shouldSkipAutomatic(Context context, int code) {
        Map<String, ?> saved = resultStore(context).getAll();
        if (code <= BuildConfig.VERSION_CODE || !Integer.valueOf(code).equals(saved.get(CODE))) return false;
        Result result = recover(context, saved);
        return result == Result.CONFIRMATION_REQUIRED || result == Result.INSTALLING;
    }

    private static Result recover(Context context, Map<String, ?> saved) {
        Object name = saved.get(RESULT_KEY);
        if (name == null) return Result.NONE;
        for (Result result : Result.values()) {
            if (result != Result.INSTALLING && result.name().equals(name)) return result;
        }
        if (!Result.INSTALLING.name().equals(name)) return Result.FAILED;
        if (!(saved.get(CODE) instanceof Integer code) || code <= 0) return Result.FAILED;
        if (BuildConfig.VERSION_CODE >= code) return Result.INSTALLED;
        if (!(saved.get(SESSION) instanceof Integer id) || id < 0
                || !(saved.get(ATTEMPT) instanceof String token) || token.isEmpty()
                || !(saved.get(AUTOMATIC) instanceof Boolean)) return Result.FAILED;
        if (preparing.get()) return Result.INSTALLING;
        try {
            PackageInstaller installer = context.getPackageManager().getPackageInstaller();
            for (PackageInstaller.SessionInfo info : installer.getMySessions()) {
                if (info.getSessionId() != id || !ApkChecks.PACKAGE.equals(info.getAppPackageName())) continue;
                // A session can be active while its APK is still being written. Only commit seals it.
                if (info.isSealed()) return Result.INSTALLING;
                abandon(installer, id);
                break;
            }
        } catch (RuntimeException unavailable) {
            // submit checks ownership and session state again before creating another session.
            return Result.FAILED;
        }
        return Result.FAILED;
    }

    public static boolean isInstalling(Context context) {
        return preparing.get() || lastResult(context) == Result.INSTALLING;
    }

    /** Call on disk with the requesting activity. Jobs must provide their original consent guard. */
    @WorkerThread
    @RequiresPermission(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    public static void install(Context context, File apk, UpdateRelease release, boolean automatic)
            throws IOException {
        if (automatic) throw new IOException("Missing job guard");
        submit(context, apk, release, false, () -> {
            GymApplication app = (GymApplication) context.getApplicationContext();
            ApkChecks.require(!app.container().activeSessions.hasWorkoutForUpdate());
        });
    }

    @WorkerThread
    @RequiresPermission(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    static void installAutomatic(Context context, File apk, UpdateRelease release, UpdateWork.CommitGuard guard)
            throws IOException {
        submit(context, apk, release, true, guard);
    }

    @RequiresPermission(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    private static void submit(Context context, File apk, UpdateRelease release, boolean automatic,
                               UpdateWork.CommitGuard guard) throws IOException {
        if (!preparing.compareAndSet(false, true)) throw new IOException("Update already in progress");
        try {
            Context app = context.getApplicationContext();
            SharedPreferences store = resultStore(app);
            PackageInstaller installer = app.getPackageManager().getPackageInstaller();
            // Also cover death between createSession and saving its id. Only this app's own
            // sessions for FlowGym are eligible for recovery; never abandon a submitted update.
            for (PackageInstaller.SessionInfo info : installer.getMySessions()) {
                if (!ApkChecks.PACKAGE.equals(info.getAppPackageName())) continue;
                if (info.isSealed()) throw new IOException("Update already submitted");
                abandon(installer, info.getSessionId());
            }
            try {
                prepare(context, apk, release, automatic, installer, store, guard);
            } catch (IOException | RuntimeException error) {
                finish(store, Result.FAILED);
                if (error instanceof IOException) throw (IOException) error;
                throw new IOException("Could not submit update", error);
            }
        } catch (RuntimeException unavailable) {
            throw new IOException("Package installer unavailable", unavailable);
        } finally {
            preparing.set(false);
        }
    }

    @RequiresPermission(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    private static void prepare(Context context, File apk, UpdateRelease release, boolean automatic,
                                PackageInstaller installer, SharedPreferences store,
                                UpdateWork.CommitGuard guard) throws IOException {
        ReleaseMetadata.validate(release);
        ApkChecks.require(ApkChecks.PACKAGE.equals(context.getPackageName()));
        checkAccess(context, automatic);
        File file = apk.getCanonicalFile();
        ApkChecks.require(file.toPath().startsWith(context.getDataDir().getCanonicalFile().toPath()));
        ApkChecks.require(file.isFile() && file.length() == release.size());
        ApkChecks.checkArchive(context.getPackageManager(), file, release);

        SessionParams params = new SessionParams(SessionParams.MODE_FULL_INSTALL);
        params.setSize(release.size());
        params.setAppPackageName(ApkChecks.PACKAGE);
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(automatic ? SessionParams.USER_ACTION_NOT_REQUIRED
                    : SessionParams.USER_ACTION_REQUIRED);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE);
        }
        int id = installer.createSession(params);
        boolean submitted = false;
        String token = UUID.randomUUID().toString();
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (FileInputStream input = new FileInputStream(file);
                 OutputStream output = session.openWrite("base.apk", 0, release.size())) {
                ApkChecks.copy(input, output, release);
                session.fsync(output);
            }
            checkAccess(context, automatic);
            recordSession(context, store, automatic, id, token, release.code());
            PendingIntent result = callback(context, token);
            checkAccess(context, automatic);
            // Verification, copying and fsync can outlive the preflight workout and network checks.
            // A failed guard takes the same abandon-and-clean-up path as a failed session write.
            guard.check();
            session.commit(result.getIntentSender());
            submitted = true;
        } finally {
            if (!submitted) {
                abandon(installer, id);
                callback(context, token).cancel();
            }
        }
    }

    @RequiresPermission(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    private static void checkAccess(Context context, boolean automatic) throws IOException {
        ApkChecks.require(!Thread.currentThread().isInterrupted());
        ApkChecks.require(context.getPackageManager().canRequestPackageInstalls());
        if (automatic) {
            ApkChecks.require(Build.VERSION.SDK_INT >= 31 && UpdatePreferences.isAutomatic(context));
        } else {
            ApkChecks.require(context instanceof Activity && context instanceof LifecycleOwner);
            Activity activity = (Activity) context;
            ApkChecks.require(!activity.isFinishing() && !activity.isDestroyed());
        }
    }

    static PendingIntent callback(Context context, String token) {
        Intent intent = new Intent(context, InstallResultReceiver.class)
                .setAction(ACTION).setData(Uri.parse("flowgym-install://result/" + token));
        // Android fills the status extras; fix the destination and the unguessable attempt URI.
        int flags = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        return PendingIntent.getBroadcast(context, 0, intent, flags);
    }

    @Nullable
    static Activity foregroundRequester() {
        Activity activity = requester.get();
        if (activity instanceof LifecycleOwner owner && !activity.isFinishing() && !activity.isDestroyed()
                && owner.getLifecycle().getCurrentState() == Lifecycle.State.RESUMED) {
            return activity;
        }
        return null;
    }

    private static synchronized void recordSession(Context context, SharedPreferences store,
                                                  boolean automatic, int id, String token, int code)
            throws IOException {
        requester = new WeakReference<>(automatic ? null : (Activity) context);
        ApkChecks.require(store.edit().putInt(SESSION, id).putString(ATTEMPT, token)
                .putBoolean(AUTOMATIC, automatic).putInt(CODE, code)
                .putString(RESULT_KEY, Result.INSTALLING.name()).commit());
    }

    static synchronized void finish(SharedPreferences store, Result result) {
        requester.clear();
        store.edit().remove(SESSION).remove(ATTEMPT).remove(AUTOMATIC)
                .putString(RESULT_KEY, result.name()).apply();
    }

    static void abandon(PackageInstaller installer, int id) {
        try {
            installer.abandonSession(id);
        } catch (RuntimeException expired) {
            // The system may already have dropped the session.
        }
    }
}
