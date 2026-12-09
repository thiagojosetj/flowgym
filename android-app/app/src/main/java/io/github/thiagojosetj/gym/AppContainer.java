package io.github.thiagojosetj.gym;

import android.content.Context;
import android.util.Log;

import java.time.Clock;
import java.time.ZoneId;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.HttpTransport;
import io.github.thiagojosetj.gym.data.remote.UrlConnectionHttpTransport;
import io.github.thiagojosetj.gym.data.repository.AccountRepository;
import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.BodyMeasurementRepository;
import io.github.thiagojosetj.gym.data.repository.ExerciseRepository;
import io.github.thiagojosetj.gym.data.repository.ExportRepository;
import io.github.thiagojosetj.gym.data.repository.GoalRepository;
import io.github.thiagojosetj.gym.data.repository.HistoryRepository;
import io.github.thiagojosetj.gym.data.repository.PersonalRecordRepository;
import io.github.thiagojosetj.gym.data.repository.ProgressRepository;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.data.repository.ShareRepository;
import io.github.thiagojosetj.gym.data.repository.TechniqueRepository;
import io.github.thiagojosetj.gym.data.repository.TemplateRepository;
import io.github.thiagojosetj.gym.data.repository.UserRepository;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.data.sync.SyncEngine;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.service.SyncScheduler;

/**
 * Composition root (manual dependency injection, ADR-0005).
 *
 * <p>This is the one place that decides which implementation of each dependency the app uses and
 * how long it lives. It is created once by {@link GymApplication}; screens receive what they need
 * through ViewModel factories and never build repositories or databases themselves.
 */
public final class AppContainer {

    private static final String TAG = "AppContainer";

    public final AppExecutors executors;
    public final Clock clock;
    /** Where the person is. Named beside the clock because a date needs both (see Today). */
    public final ZoneId zone;
    public final AppDatabase database;
    public final IdGenerator ids;
    public final UiPreferences uiPreferences;
    public final SecureTokenStore tokenStore;
    public final FlowGymApiClient apiClient;
    public final SyncEngine syncEngine;
    public final SyncScheduler syncScheduler;
    public final AccountRepository account;
    public final UserRepository users;
    public final ExerciseRepository exercises;
    public final TemplateRepository templates;
    public final TechniqueRepository techniques;
    public final SettingsRepository settings;
    public final ActiveSessionRepository activeSessions;
    public final HistoryRepository history;
    public final ProgressRepository progress;
    public final PersonalRecordRepository personalRecords;
    public final AchievementRepository achievements;
    public final BodyMeasurementRepository bodyMeasurements;
    public final RoutineReminderScheduler routineReminders;
    public final RoutineRepository routines;
    public final GoalRepository goals;
    public final ShareRepository sharing;
    public final ExportRepository export;
    private final CatalogSeeder catalogSeeder;

    /** Production wiring. */
    public static AppContainer create(Context context) {
        Context app = context.getApplicationContext();
        return new AppContainer(
                AppDatabase.open(app),
                AppExecutors.create(),
                // The device's zone, not UTC. Every instant this clock produces is the same
                // either way - millis() does not know about zones - but "today" does: a screen
                // asking LocalDate.now(clock) under a UTC clock would roll over to tomorrow at
                // 21:00 in Sao Paulo, and the calendar would open on a month the person is not
                // in yet. The day always means the day where the person is (section 11).
                Clock.systemDefaultZone(),
                ZoneId.systemDefault(),
                IdGenerator.UUID_V7,
                () -> app.getAssets().open(CatalogSeeder.ASSET_PATH),
                new UiPreferences(app.getSharedPreferences(UiPreferences.FILE_NAME, Context.MODE_PRIVATE)),
                RoutineReminderScheduler.workManagerGateway(app),
                SecureTokenStore.forProduction(app),
                new UrlConnectionHttpTransport(),
                SyncScheduler.workManagerGateway(app));
    }

    /** Convenience constructor for tests using a no-op reminder gateway. */
    public AppContainer(AppDatabase database, AppExecutors executors, Clock clock, ZoneId zone,
                        IdGenerator ids, CatalogSeeder.Source catalogSource, UiPreferences uiPreferences) {
        this(database, executors, clock, zone, ids, catalogSource, uiPreferences,
                RoutineReminderScheduler.noOpGateway());
    }

    /** Convenience constructor for tests specifying only the reminder gateway. */
    public AppContainer(AppDatabase database, AppExecutors executors, Clock clock, ZoneId zone,
                        IdGenerator ids, CatalogSeeder.Source catalogSource, UiPreferences uiPreferences,
                        RoutineReminderScheduler.WorkGateway reminderGateway) {
        this(database, executors, clock, zone, ids, catalogSource, uiPreferences,
                reminderGateway,
                new SecureTokenStore(
                        new java.io.File(System.getProperty("java.io.tmpdir"),
                                "flowgym-test-tokens-" + System.nanoTime() + ".enc"),
                        new SecureTokenStore.SoftwareAesGcmCipherBox(new byte[32])),
                request -> {
                    throw new java.io.IOException("Offline in unit test");
                },
                SyncScheduler.noOpGateway());
    }

    /** Explicit wiring, also used by tests (in-memory database, direct executors, fixed clock). */
    public AppContainer(AppDatabase database, AppExecutors executors, Clock clock, ZoneId zone,
                        IdGenerator ids, CatalogSeeder.Source catalogSource, UiPreferences uiPreferences,
                        RoutineReminderScheduler.WorkGateway reminderGateway,
                        SecureTokenStore tokenStore, HttpTransport httpTransport,
                        SyncScheduler.WorkGateway syncWorkGateway) {
        this.database = database;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
        this.ids = ids;
        this.uiPreferences = uiPreferences;
        this.tokenStore = tokenStore;
        this.apiClient = new FlowGymApiClient(httpTransport);
        this.catalogSeeder = new CatalogSeeder(database, catalogSource, clock);
        this.syncEngine = new SyncEngine(database, tokenStore, apiClient, catalogSeeder, clock, ids);
        this.syncScheduler = new SyncScheduler(tokenStore, syncWorkGateway);
        this.account = new AccountRepository(
                database, tokenStore, apiClient, syncEngine, syncScheduler, executors, clock, ids);
        this.users = new UserRepository(database, clock, ids);
        this.exercises = new ExerciseRepository(database, users, executors, clock);
        this.templates = new TemplateRepository(database, users, executors, clock, ids);
        this.techniques = new TechniqueRepository(database.techniqueDao(), executors);
        this.settings = new SettingsRepository(database.userSettingDao(), users, executors, clock);
        this.personalRecords = new PersonalRecordRepository(database, users, executors, ids);
        this.achievements = new AchievementRepository(
                database, users, executors, clock, () -> zone, ids);
        this.routineReminders = new RoutineReminderScheduler(
                database, clock, () -> zone, executors, reminderGateway);
        // The zone is resolved per session (see the repository): the process can outlive a change.
        this.activeSessions = new ActiveSessionRepository(database, users, personalRecords,
                achievements, routineReminders, syncScheduler, executors, clock, () -> zone, ids);
        this.history = new HistoryRepository(
                database, personalRecords, achievements, routineReminders, executors, clock);
        this.progress = new ProgressRepository(database, personalRecords, executors);
        this.bodyMeasurements = new BodyMeasurementRepository(database, users, executors, clock, ids);
        this.routines = new RoutineRepository(database, users, activeSessions, routineReminders,
                executors, clock, () -> zone, ids);
        this.goals = new GoalRepository(database, users, executors, clock, ids);
        this.sharing = new ShareRepository(database, users, tokenStore, apiClient, syncScheduler,
                executors, clock, () -> zone, ids);
        this.export = new ExportRepository(database, users, executors, clock, () -> zone);
    }

    /**
     * Start-up work, queued on the single disk thread so it completes before any later write.
     * Observed lists simply update when the seed finishes.
     */
    public void start() {
        executors.diskIO().execute(() -> {
            users.ensureCurrentUser();
            bodyMeasurements.ensureDefinitions();
            achievements.ensureDefinitionsSync();
            personalRecords.ensureBackfilled();
            routineReminders.refreshSync();
            try {
                catalogSeeder.seedIfNeeded();
            } catch (Exception e) {
                // Never log catalog or user content; the exception is enough to diagnose.
                Log.e(TAG, "Catalog seeding failed", e);
            }
            syncScheduler.enqueueIfSignedIn();
        });
    }
}
