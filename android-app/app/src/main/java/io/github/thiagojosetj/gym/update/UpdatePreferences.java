package io.github.thiagojosetj.gym.update;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.Build;

import java.util.UUID;

import io.github.thiagojosetj.gym.BuildConfig;

/** Device-local consent for automatic updates. No workout data is stored here. */
public final class UpdatePreferences {
    static final int JOB_ID = 18271;
    private static final String PREFS = "automatic_updates";
    private static final String CONSENT = "consent";
    private static final long PERIOD_MS = 6 * 60 * 60 * 1000L;

    private UpdatePreferences() {}

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean supported(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !BuildConfig.DEBUG
                && (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0;
    }

    public static boolean installAllowed(Context context) {
        try {
            return context.getPackageManager().canRequestPackageInstalls();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static synchronized boolean isAutomatic(Context context) {
        return consent(context) != null;
    }

    // A new opt-in must not revive work started before revocation.
    static synchronized String consent(Context context) {
        if (!supported(context)) return null;
        Object token = preferences(context).getAll().get(CONSENT);
        return token instanceof String value && !value.isEmpty() ? value : null;
    }

    static synchronized boolean allowed(Context context, String token) {
        return token != null && token.equals(consent(context)) && installAllowed(context);
    }

    /** Enabling requires the separate Android installation permission to be granted first. */
    public static synchronized boolean setAutomatic(Context context, boolean enabled) {
        Context app = context.getApplicationContext();
        if (!supported(app) || (enabled && !installAllowed(app))) return false;
        SharedPreferences prefs = preferences(app);
        if (!enabled) {
            // Stop work even if the disk write or scheduler is unavailable.
            UpdateJobService.cancelCurrent();
            boolean saved = prefs.edit().remove(CONSENT).commit();
            return cancel(app) && saved;
        }
        String token = consent(app);
        if (token == null && !prefs.edit().putString(CONSENT, UUID.randomUUID().toString()).commit()) {
            prefs.edit().remove(CONSENT).apply();
            return false;
        }
        if (schedule(app)) return true;
        prefs.edit().remove(CONSENT).apply();
        UpdateJobService.cancelCurrent();
        cancel(app);
        return false;
    }

    /** Restore the periodic job after startup or permission changes without replacing a healthy job. */
    public static synchronized void reconcile(Context context) {
        Context app = context.getApplicationContext();
        if (consent(app) == null) {
            UpdateJobService.cancelCurrent();
            cancel(app);
            return;
        }
        // Granting permission later for a manual install must not revive an old opt-in.
        if (!installAllowed(app)) setAutomatic(app, false);
        else schedule(app);
    }

    static JobInfo jobInfo(Context context) {
        return new JobInfo.Builder(JOB_ID, new ComponentName(context, UpdateJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .setPeriodic(PERIOD_MS)
                .build();
    }

    private static boolean schedule(Context context) {
        try {
            JobScheduler scheduler = context.getSystemService(JobScheduler.class);
            return scheduler != null && (scheduler.getPendingJob(JOB_ID) != null
                    || scheduler.schedule(jobInfo(context)) == JobScheduler.RESULT_SUCCESS);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static boolean cancel(Context context) {
        try {
            JobScheduler scheduler = context.getSystemService(JobScheduler.class);
            if (scheduler == null) return false;
            scheduler.cancel(JOB_ID);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
}
