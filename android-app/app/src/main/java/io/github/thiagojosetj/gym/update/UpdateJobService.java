package io.github.thiagojosetj.gym.update;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.GymApplication;

/** A single periodic attempt. Android owns the schedule and may stop the job at any time. */
public final class UpdateJobService extends JobService {
    private static final ExecutorService WORKER =
            Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "automatic-update"));
    private static FutureTask<Void> active;
    private final Handler main = new Handler(Looper.getMainLooper());
    private FutureTask<Void> current;

    static synchronized void cancelCurrent() {
        if (active != null) active.cancel(true);
    }

    private static synchronized boolean start(FutureTask<Void> task) {
        if (active != null && !active.isDone()) return false;
        active = task;
        WORKER.execute(task);
        return true;
    }

    private static synchronized void release(FutureTask<Void> task) {
        if (active == task) active = null;
    }

    @Override public boolean onStartJob(JobParameters params) {
        String token = UpdatePreferences.consent(this);
        Network network = params.getNetwork();
        if (!UpdatePreferences.allowed(this, token) || !unmeteredDefault(network)) return false;
        AtomicBoolean cancelled = new AtomicBoolean();
        FutureTask<Void> task = new FutureTask<Void>(() -> {
            try {
                runAttempt(token, cancelled, network);
            } catch (IOException | RuntimeException unavailable) {
                // Installer and network exceptions may contain URLs or private paths.
            }
            return null;
        }) {
            @Override public boolean cancel(boolean interrupt) {
                cancelled.set(true);
                return super.cancel(interrupt);
            }

            @Override protected void done() {
                release(this);
                main.post(() -> {
                    if (current == this) {
                        current = null;
                        jobFinished(params, false);
                    }
                });
            }
        };
        current = task;
        if (!start(task)) {
            current = null;
            return false;
        }
        return true;
    }

    private boolean unmeteredDefault(Network network) {
        if (network == null) return false;
        try {
            ConnectivityManager connectivity = getSystemService(ConnectivityManager.class);
            if (connectivity == null || !network.equals(connectivity.getActiveNetwork())) return false;
            NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(network);
            return capabilities != null
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private void runAttempt(String token, AtomicBoolean cancelled, Network network) throws IOException {
        UpdateClient client = UpdateClient.onNetwork(network);
        File folder = new File(getCacheDir(), "automatic-update");
        UpdateWork.run(BuildConfig.VERSION_CODE, new UpdateWork.State() {
            @Override public boolean permitted() {
                return !cancelled.get() && UpdatePreferences.allowed(UpdateJobService.this, token)
                        && unmeteredDefault(network);
            }
            @Override public boolean workoutActive() {
                return ((GymApplication) getApplication()).container().activeSessions.hasWorkoutForUpdate();
            }
            @Override public boolean installing() { return UpdateInstaller.isInstalling(UpdateJobService.this); }
            @Override public boolean alreadyAttempted(int code) {
                return UpdateInstaller.shouldSkipAutomatic(UpdateJobService.this, code);
            }
        }, new UpdateWork.Operations() {
            @Override public UpdateRelease latest() throws IOException { return client.latest(); }
            @Override public File download(UpdateRelease release) throws IOException {
                if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cache unavailable");
                File[] leftovers = folder.listFiles();
                if (leftovers != null) for (File file : leftovers) if (file.isFile()) file.delete();
                return client.download(folder, release);
            }
            @Override public void install(File file, UpdateRelease release, UpdateWork.CommitGuard guard)
                    throws IOException {
                UpdateInstaller.installAutomatic(UpdateJobService.this, file, release, guard);
            }
        });
    }

    private void stopCurrent() {
        FutureTask<Void> task = current;
        current = null;
        if (task != null) task.cancel(true);
    }

    @Override public boolean onStopJob(JobParameters params) {
        stopCurrent();
        return false; // The periodic schedule remains in place.
    }

    @Override public void onDestroy() {
        stopCurrent();
        super.onDestroy();
    }
}
