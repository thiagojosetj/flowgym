package io.github.thiagojosetj.gym.service;

import android.content.Context;
import android.util.Log;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;

/**
 * Schedules deferred synchronization via WorkManager with {@link NetworkType#CONNECTED} and
 * exponential backoff (docs/SYNC.md §2).
 */
public final class SyncScheduler {

    private static final String TAG = "SyncScheduler";
    public static final String UNIQUE_ONE_TIME_WORK = "flowgym_sync_now";
    public static final String UNIQUE_PERIODIC_WORK = "flowgym_sync_periodic";
    public static final long BACKOFF_DELAY_SECONDS = 30L;
    public static final long PERIODIC_INTERVAL_HOURS = 6L;

    public interface WorkGateway {
        void enqueueImmediate();

        void ensurePeriodic();

        void cancelAll();
    }

    private final SecureTokenStore tokenStore;
    private final WorkGateway gateway;

    public SyncScheduler(SecureTokenStore tokenStore, WorkGateway gateway) {
        this.tokenStore = tokenStore;
        this.gateway = gateway;
    }

    public static WorkGateway workManagerGateway(Context context) {
        Context appContext = context.getApplicationContext();
        return new WorkGateway() {
            @Override
            public void enqueueImmediate() {
                Constraints constraints = new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build();
                OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(SyncWorker.class)
                        .setConstraints(constraints)
                        .setBackoffCriteria(
                                BackoffPolicy.EXPONENTIAL,
                                BACKOFF_DELAY_SECONDS,
                                TimeUnit.SECONDS)
                        .build();
                try {
                    WorkManager.getInstance(appContext).enqueueUniqueWork(
                            UNIQUE_ONE_TIME_WORK, ExistingWorkPolicy.REPLACE, request);
                } catch (IllegalStateException e) {
                    Log.w(TAG, "WorkManager unavailable when enqueueing sync", e);
                }
            }

            @Override
            public void ensurePeriodic() {
                Constraints constraints = new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build();
                PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                        SyncWorker.class, PERIODIC_INTERVAL_HOURS, TimeUnit.HOURS)
                        .setConstraints(constraints)
                        .setBackoffCriteria(
                                BackoffPolicy.EXPONENTIAL,
                                BACKOFF_DELAY_SECONDS,
                                TimeUnit.SECONDS)
                        .build();
                try {
                    WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                            UNIQUE_PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request);
                } catch (IllegalStateException e) {
                    Log.w(TAG, "WorkManager unavailable when scheduling periodic sync", e);
                }
            }

            @Override
            public void cancelAll() {
                try {
                    WorkManager wm = WorkManager.getInstance(appContext);
                    wm.cancelUniqueWork(UNIQUE_ONE_TIME_WORK);
                    wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK);
                } catch (IllegalStateException e) {
                    Log.w(TAG, "WorkManager unavailable when cancelling sync", e);
                }
            }
        };
    }

    public static WorkGateway noOpGateway() {
        return new WorkGateway() {
            @Override
            public void enqueueImmediate() {
            }

            @Override
            public void ensurePeriodic() {
            }

            @Override
            public void cancelAll() {
            }
        };
    }

    public void enqueueIfSignedIn() {
        if (tokenStore.load() != null) {
            gateway.enqueueImmediate();
            gateway.ensurePeriodic();
        }
    }

    public void cancelAll() {
        gateway.cancelAll();
    }
}
