package io.github.thiagojosetj.gym.service;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.data.sync.SyncEngine;

/**
 * Background WorkManager worker running {@link SyncEngine#syncNow()} when network is available
 * (docs/SYNC.md §2).
 */
public final class SyncWorker extends Worker {

    private static final String TAG = "SyncWorker";

    @Nullable
    private final SyncEngine overrideEngine;

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
        this.overrideEngine = null;
    }

    @VisibleForTesting
    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params,
                      @NonNull SyncEngine syncEngine) {
        super(context, params);
        this.overrideEngine = syncEngine;
    }

    @NonNull
    @Override
    public Result doWork() {
        SyncEngine engine = overrideEngine;
        if (engine == null) {
            Context appContext = getApplicationContext();
            if (!(appContext instanceof GymApplication gymApp)) {
                return Result.failure();
            }
            AppContainer container = gymApp.container();
            engine = container.syncEngine;
        }
        try {
            SyncEngine.SyncResult result = engine.syncNow();
            return mapOutcome(result.outcome);
        } catch (RuntimeException e) {
            Log.e(TAG, "Unexpected error during background sync", e);
            return Result.failure();
        }
    }

    @VisibleForTesting
    static Result mapOutcome(SyncEngine.Outcome outcome) {
        return switch (outcome) {
            case SUCCESS, OFFLINE_NO_ACCOUNT -> Result.success();
            case RETRY_TRANSIENT -> Result.retry();
            case AUTH_EXPIRED, FAILED_PERMANENT -> Result.failure();
        };
    }
}
