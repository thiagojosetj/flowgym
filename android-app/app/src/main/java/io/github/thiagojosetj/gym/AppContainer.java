package io.github.thiagojosetj.gym;

import android.content.Context;
import android.util.Log;

import java.time.Clock;
import java.time.ZoneId;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.repository.AchievementRepository;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.seed.AchievementCatalog;
import io.github.thiagojosetj.gym.data.repository.BackupRepository;
import io.github.thiagojosetj.gym.data.repository.BodyCompositionRepository;
import io.github.thiagojosetj.gym.data.repository.BodyWeightRepository;
import io.github.thiagojosetj.gym.data.repository.ExerciseRepository;
import io.github.thiagojosetj.gym.data.repository.HistoryRepository;
import io.github.thiagojosetj.gym.data.repository.ProgressRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.data.repository.TechniqueRepository;
import io.github.thiagojosetj.gym.data.repository.TemplateRepository;
import io.github.thiagojosetj.gym.data.repository.UserRepository;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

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
    private final Supplier<ZoneId> deviceZone;

    public ZoneId currentZone() { return deviceZone.get(); }
    public final AppDatabase database;
    public final IdGenerator ids;
    public final UiPreferences uiPreferences;
    public final UserRepository users;
    public final ExerciseRepository exercises;
    public final TemplateRepository templates;
    public final TechniqueRepository techniques;
    public final SettingsRepository settings;
    public final ActiveSessionRepository activeSessions;
    public final AchievementRepository achievements;
    private final Runnable installAchievements;
    public final HistoryRepository history;
    public final ProgressRepository progress;
    public final BodyWeightRepository bodyWeights;
    public final BackupRepository backups;
    public final BodyCompositionRepository bodyComposition;
    public final io.github.thiagojosetj.gym.data.repository.RoutineRepository routines;
    private final CatalogSeeder catalogSeeder;

    /** Production wiring. */
    public static AppContainer create(Context context) {
        Context app = context.getApplicationContext();
        return new AppContainer(
                app, AppDatabase.open(app),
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
                ZoneId::systemDefault);
    }

    /** Explicit wiring, also used by tests (in-memory database, direct executors, fixed clock). */
    public AppContainer(Context context, AppDatabase database, AppExecutors executors, Clock clock, ZoneId zone,
                        IdGenerator ids, CatalogSeeder.Source catalogSource, UiPreferences uiPreferences) {
        this(context, database, executors, clock, zone, ids, catalogSource, uiPreferences, () -> zone);
    }

    private AppContainer(Context context, AppDatabase database, AppExecutors executors, Clock clock, ZoneId zone,
                         IdGenerator ids, CatalogSeeder.Source catalogSource, UiPreferences uiPreferences,
                         Supplier<ZoneId> deviceZone) {
        this.database = database;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
        this.deviceZone = deviceZone;
        this.ids = ids;
        this.uiPreferences = uiPreferences;
        this.users = new UserRepository(database, clock, ids);
        this.exercises = new ExerciseRepository(database, users, executors, clock);
        this.templates = new TemplateRepository(database, users, executors, clock, ids);
        this.techniques = new TechniqueRepository(database.techniqueDao(), executors);
        this.settings = new SettingsRepository(database.userSettingDao(), users, executors, clock);
        // The zone is resolved per session (see the repository): the process can outlive a change.
        this.achievements = new AchievementRepository(database, users, executors, ids);
        this.installAchievements = () -> AchievementCatalog.install(context, database);
        this.activeSessions = new ActiveSessionRepository(database, users, executors, clock,
                deviceZone, ids, achievements,
                () -> io.github.thiagojosetj.gym.update.UpdateInstaller.isInstalling(context));
        this.history = new HistoryRepository(database, executors, clock);
        this.progress = new ProgressRepository(database, executors);
        this.backups = new BackupRepository(context.getContentResolver(), database, executors);
        this.bodyComposition = new BodyCompositionRepository(database, users, executors, clock,
                deviceZone, ids);
        this.bodyWeights = new BodyWeightRepository(database, users, executors, clock,
                deviceZone, ids);
        this.routines = new io.github.thiagojosetj.gym.data.repository.RoutineRepository(
                database, users, activeSessions, executors, clock, ids, deviceZone);
        this.catalogSeeder = new CatalogSeeder(database, catalogSource, clock);
    }

    /**
     * Start-up work, queued on the single disk thread so it completes before any later write.
     * Observed lists simply update when the seed finishes.
     */
    public void start() {
        executors.diskIO().execute(() -> {
            users.ensureCurrentUser();
            try {
                catalogSeeder.seedIfNeeded();
            } catch (Exception e) {
                // Keep exception messages out of logs, including paths and catalog contents.
                Log.e(TAG, "Catalog seeding failed");
            }
            try {
                installAchievements.run();
                achievements.refreshAfterWorkout();
            } catch (RuntimeException unavailable) {
                Log.w(TAG, "Achievement catalog unavailable");
            }
        });
    }
}
