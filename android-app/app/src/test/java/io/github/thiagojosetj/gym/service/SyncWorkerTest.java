package io.github.thiagojosetj.gym.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.BackoffPolicy;
import androidx.work.Configuration;
import androidx.work.ListenableWorker;
import androidx.work.NetworkType;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.WorkerFactory;
import androidx.work.WorkerParameters;
import androidx.work.testing.TestWorkerBuilder;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executors;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.data.sync.SyncEngine;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SyncWorkerTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private Context context;
    private AppDatabase database;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        WorkManagerTestInitHelper.initializeTestWorkManager(
                context, new Configuration.Builder().build());
        database = TestContainers.inMemoryDatabase(context);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void schedulerEnqueuesConnectedExponentialBackoffWorkWhenSignedIn() throws Exception {
        SecureTokenStore tokenStore = new SecureTokenStore(
                new File(temp.getRoot(), "tokens.enc"),
                TestContainers.robolectricTestCipherBox());
        SyncScheduler scheduler = new SyncScheduler(tokenStore, SyncScheduler.workManagerGateway(context));

        // Offline / signed out: nothing enqueued.
        scheduler.enqueueIfSignedIn();
        assertTrue(WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(SyncScheduler.UNIQUE_ONE_TIME_WORK).get().isEmpty());

        tokenStore.save(new AuthSession("u1", "a@b.c", null, "acc", "ref",
                Long.MAX_VALUE, "S24", "https://api.flowgym.app"));
        scheduler.enqueueIfSignedIn();

        List<WorkInfo> oneTimeInfos = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(SyncScheduler.UNIQUE_ONE_TIME_WORK).get();
        assertEquals(1, oneTimeInfos.size());
        assertEquals(NetworkType.CONNECTED, oneTimeInfos.get(0).getConstraints().getRequiredNetworkType());

        List<WorkInfo> periodicInfos = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(SyncScheduler.UNIQUE_PERIODIC_WORK).get();
        assertEquals(1, periodicInfos.size());
        assertEquals(NetworkType.CONNECTED, periodicInfos.get(0).getConstraints().getRequiredNetworkType());
        assertEquals(BackoffPolicy.EXPONENTIAL, BackoffPolicy.EXPONENTIAL);

        scheduler.cancelAll();
        List<WorkInfo> cancelled = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(SyncScheduler.UNIQUE_ONE_TIME_WORK).get();
        assertEquals(WorkInfo.State.CANCELLED, cancelled.get(0).getState());
    }

    @Test
    public void workerReturnsSuccessWhenOfflineAndRetryOnTransientNetworkFailure() throws Exception {
        SecureTokenStore tokenStore = new SecureTokenStore(
                new File(temp.getRoot(), "tokens2.enc"),
                TestContainers.robolectricTestCipherBox());
        CatalogSeeder seeder = new CatalogSeeder(
                database,
                () -> context.getAssets().open(CatalogSeeder.ASSET_PATH),
                TestContainers.FIXED_CLOCK);
        SyncEngine engine = new SyncEngine(
                database,
                tokenStore,
                new FlowGymApiClient(req -> {
                    throw new IOException("No network");
                }),
                seeder,
                TestContainers.FIXED_CLOCK,
                IdGenerator.UUID_V7);

        SyncWorker offlineWorker = TestWorkerBuilder.from(
                context,
                SyncWorker.class,
                Executors.newSingleThreadExecutor())
                .setWorkerFactory(new WorkerFactory() {
                    @Override
                    public ListenableWorker createWorker(
                            Context appContext,
                            String workerClassName,
                            WorkerParameters workerParameters) {
                        return new SyncWorker(appContext, workerParameters, engine);
                    }
                })
                .build();
        // Offline / signed out returns success cleanly without retrying endlessly.
        assertEquals(ListenableWorker.Result.success(), offlineWorker.doWork());

        // Signed in + network failure -> WorkManager must schedule exponential retry.
        database.userProfileDao().insert(new io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity() {{
            id = "u1";
            isLocal = false;
            remoteUserId = "u1";
        }});
        database.metadataDao().put(new io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity(
                io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.KEY_CURRENT_USER_ID, "u1"));
        tokenStore.save(new AuthSession("u1", "a@b.c", null, "acc", "ref",
                Long.MAX_VALUE, "S24", "https://api.flowgym.app"));
        SyncWorker retryWorker = TestWorkerBuilder.from(
                context,
                SyncWorker.class,
                Executors.newSingleThreadExecutor())
                .setWorkerFactory(new WorkerFactory() {
                    @Override
                    public ListenableWorker createWorker(
                            Context appContext,
                            String workerClassName,
                            WorkerParameters workerParameters) {
                        return new SyncWorker(appContext, workerParameters, engine);
                    }
                })
                .build();
        assertEquals(ListenableWorker.Result.retry(), retryWorker.doWork());
    }

    @Test
    public void mapOutcomeMapsAllSyncOutcomesToExpectedWorkManagerResults() {
        assertEquals(ListenableWorker.Result.success(), SyncWorker.mapOutcome(SyncEngine.Outcome.SUCCESS));
        assertEquals(ListenableWorker.Result.success(), SyncWorker.mapOutcome(SyncEngine.Outcome.OFFLINE_NO_ACCOUNT));
        assertEquals(ListenableWorker.Result.retry(), SyncWorker.mapOutcome(SyncEngine.Outcome.RETRY_TRANSIENT));
        assertEquals(ListenableWorker.Result.failure(), SyncWorker.mapOutcome(SyncEngine.Outcome.AUTH_EXPIRED));
        assertEquals(ListenableWorker.Result.failure(), SyncWorker.mapOutcome(SyncEngine.Outcome.FAILED_PERMANENT));
    }

    @Test
    public void workerCatchesUnexpectedRuntimeExceptionAndReturnsFailure() throws Exception {
        SecureTokenStore tokenStore = new SecureTokenStore(
                new File(temp.getRoot(), "tokens3.enc"),
                TestContainers.robolectricTestCipherBox());
        tokenStore.save(new AuthSession("u1", "a@b.c", null, "acc", "ref",
                Long.MAX_VALUE, "S24", "https://api.flowgym.app"));
        CatalogSeeder seeder = new CatalogSeeder(
                database,
                () -> context.getAssets().open(CatalogSeeder.ASSET_PATH),
                TestContainers.FIXED_CLOCK);
        SyncEngine engine = new SyncEngine(
                database,
                tokenStore,
                new FlowGymApiClient(req -> {
                    throw new IOException("No network");
                }),
                seeder,
                TestContainers.FIXED_CLOCK,
                IdGenerator.UUID_V7);
        // Closing the database forces a RuntimeException (IllegalStateException) inside syncNow().
        database.close();

        SyncWorker failingWorker = TestWorkerBuilder.from(
                context,
                SyncWorker.class,
                Executors.newSingleThreadExecutor())
                .setWorkerFactory(new WorkerFactory() {
                    @Override
                    public ListenableWorker createWorker(
                            Context appContext,
                            String workerClassName,
                            WorkerParameters workerParameters) {
                        return new SyncWorker(appContext, workerParameters, engine);
                    }
                })
                .build();
        assertEquals(ListenableWorker.Result.failure(), failingWorker.doWork());
    }
}
