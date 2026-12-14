package io.github.thiagojosetj.gym.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.annotation.Nullable;
import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.Data;
import androidx.work.ListenableWorker;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.testing.TestWorkerBuilder;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * Scheduling, cancellation, finish/delete refresh, real WorkManager enqueuing, and
 * {@link RoutineReminderWorker} notification checks for routine reminders (ROU-04, ADR-0044).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR")
public class RoutineReminderSchedulerTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private MutableClock clock;
    private RecordingGateway gateway;
    private AppContainer app;
    private LocalDate monday;

    private static final class RecordingGateway implements RoutineReminderScheduler.WorkGateway {
        int scheduleCount;
        int cancelCount;
        long lastDelayMillis;
        @Nullable
        String lastRoutineId;
        @Nullable
        String lastDateIso;

        @Override
        public void schedule(long delayMillis, String routineId, String workoutDateIso,
                             String templateId, @Nullable String label) {
            scheduleCount++;
            lastDelayMillis = delayMillis;
            lastRoutineId = routineId;
            lastDateIso = workoutDateIso;
        }

        @Override
        public void cancel() {
            cancelCount++;
            lastDateIso = null;
        }
    }

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        // 2026-09-21 06:00 UTC (Monday).
        clock = MutableClock.at("2026-09-21T06:00:00Z");
        gateway = new RecordingGateway();
        app = TestContainers.create(context, database, clock, gateway);
        app.start();
        monday = LocalDate.of(2026, 9, 21);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void schedulesWithPolicyDelayAndRefreshesOnFinishDeleteAndDisable() throws Exception {
        String pushId = createTemplate(app, "Push A");
        String pullId = createTemplate(app, "Pull A");
        // Reminder at 08:00 with 15 min lead => triggers at 07:45 (105 min from 06:00).
        RoutineReminderConfig config = new RoutineReminderConfig(true, LocalTime.of(8, 0), 15);
        String routineId = saveCycleRoutine(app, pushId, pullId, monday, config);

        assertEquals(routineId, gateway.lastRoutineId);
        assertEquals("2026-09-21", gateway.lastDateIso);
        assertEquals(Duration.ofMinutes(105).toMillis(), gateway.lastDelayMillis);

        // Start & finish Monday's planned workout -> scheduler must advance to Wednesday!
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.routines.startPlannedWorkout(routineId, monday, pushId, sessionId::set, this::fail);
        completeAndFinish(app, sessionId.get());
        assertEquals("2026-09-23", gateway.lastDateIso);

        // Soft-deleting Monday's session restores Monday's reminder while 06:00 < 07:45.
        AtomicReference<Boolean> deleted = new AtomicReference<>();
        app.history.delete(sessionId.get(), deleted::set, this::fail);
        assertTrue(Boolean.TRUE.equals(deleted.get()));
        assertEquals("2026-09-21", gateway.lastDateIso);

        // Disabling reminder cancels unique work explicitly.
        int cancelsBeforeDisable = gateway.cancelCount;
        app.routines.updateReminder(routineId,
                new RoutineReminderConfig(false, LocalTime.of(8, 0), 15),
                () -> { }, this::fail);
        assertEquals(cancelsBeforeDisable + 1, gateway.cancelCount);
    }

    @Test
    public void workManagerGatewayEnqueuesAndCancelsRealUniqueWork() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        WorkManagerTestInitHelper.initializeTestWorkManager(context);
        RoutineReminderScheduler.WorkGateway wmGateway =
                RoutineReminderScheduler.workManagerGateway(context);

        wmGateway.schedule(60_000L, "routine-1", "2026-09-21", "tpl-1", "Push");
        List<WorkInfo> scheduled = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(RoutineReminderScheduler.UNIQUE_WORK_NAME).get();
        assertEquals(1, scheduled.size());
        assertEquals(WorkInfo.State.ENQUEUED, scheduled.get(0).getState());

        wmGateway.cancel();
        List<WorkInfo> cancelled = WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(RoutineReminderScheduler.UNIQUE_WORK_NAME).get();
        assertEquals(1, cancelled.size());
        assertEquals(WorkInfo.State.CANCELLED, cancelled.get(0).getState());
    }

    @Test
    public void workerPostsNotificationOnlyWhenTodaysWorkoutIsStillPending() throws Exception {
        TestGymApplication testApp = ApplicationProvider.getApplicationContext();
        Shadows.shadowOf(testApp).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        assertEquals(PackageManager.PERMISSION_GRANTED, ContextCompat.checkSelfPermission(
                testApp, android.Manifest.permission.POST_NOTIFICATIONS));

        WorkManagerTestInitHelper.initializeTestWorkManager(testApp);
        AppContainer liveApp = testApp.container();
        String pushId = createTemplate(liveApp, "Push Segunda");
        String pullId = createTemplate(liveApp, "Pull Quarta");
        LocalDate appToday = LocalDate.of(2026, 9, 21);
        String routineId = saveCycleRoutineWithLabels(liveApp, pushId, pullId, appToday,
                null, new RoutineReminderConfig(true, LocalTime.of(19, 0), 30));

        Data input = new Data.Builder()
                .putString(RoutineReminderScheduler.KEY_ROUTINE_ID, routineId)
                .putString(RoutineReminderScheduler.KEY_WORKOUT_DATE, appToday.toString())
                .putString(RoutineReminderScheduler.KEY_TEMPLATE_ID, pushId)
                .build();

        RoutineReminderWorker worker = TestWorkerBuilder.from(
                testApp, RoutineReminderWorker.class, Executors.newSingleThreadExecutor())
                .setInputData(input)
                .build();
        assertEquals(ListenableWorker.Result.success(), worker.doWork());

        NotificationManager nm = ContextCompat.getSystemService(
                testApp, NotificationManager.class);
        assertNotNull(nm);
        List<Notification> posted = Shadows.shadowOf(nm).getAllNotifications();
        assertEquals(1, posted.size());
        String title = posted.get(0).extras.getString(Notification.EXTRA_TITLE);
        assertNotNull(title);
        assertTrue(title.contains("Push Segunda"));

        // Clear notifications, finish today's session, and re-run worker -> must NOT notify again.
        nm.cancelAll();
        AtomicReference<String> sessionId = new AtomicReference<>();
        liveApp.routines.startPlannedWorkout(routineId, appToday, pushId, sessionId::set,
                this::fail);
        completeAndFinish(liveApp, sessionId.get());

        RoutineReminderWorker workerAfterFinish = TestWorkerBuilder.from(
                testApp, RoutineReminderWorker.class, Executors.newSingleThreadExecutor())
                .setInputData(input)
                .build();
        assertEquals(ListenableWorker.Result.success(), workerAfterFinish.doWork());
        assertTrue("worker must not notify after today's workout is completed",
                Shadows.shadowOf(nm).getAllNotifications().isEmpty());
    }

    @Test
    public void disablingRoutineRemindersCancelsWorkAndReenablingReschedules() {
        String pushId;
        try {
            pushId = createTemplate(app, "Push");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        saveCycleRoutine(app, pushId, pushId, monday,
                new RoutineReminderConfig(true, LocalTime.of(8, 0), 15));
        int schedulesBeforeDisable = gateway.scheduleCount;

        app.settings.setRoutineRemindersEnabled(false);
        app.routineReminders.refreshSync();

        assertEquals(schedulesBeforeDisable, gateway.scheduleCount);
        assertTrue("disabling reminders must cancel scheduled work", gateway.cancelCount > 0);

        app.settings.setRoutineRemindersEnabled(true);
        app.routineReminders.refreshSync();

        assertEquals(schedulesBeforeDisable + 1, gateway.scheduleCount);
    }

    @Test
    public void workerSuppressesNotificationWhenGlobalRemindersSwitchIsOff() throws Exception {
        TestGymApplication testApp = ApplicationProvider.getApplicationContext();
        Shadows.shadowOf(testApp).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        WorkManagerTestInitHelper.initializeTestWorkManager(testApp);
        AppContainer liveApp = testApp.container();

        String pushId = createTemplate(liveApp, "Push Quinta");
        LocalDate appToday = LocalDate.of(2026, 9, 21);
        String routineId = saveCycleRoutineWithLabels(liveApp, pushId, pushId, appToday,
                "Push Quinta", new RoutineReminderConfig(true, LocalTime.of(19, 0), 30));
        // Race case: global switch turned off after work was already enqueued.
        liveApp.settings.setRoutineRemindersEnabled(false);

        Data input = new Data.Builder()
                .putString(RoutineReminderScheduler.KEY_ROUTINE_ID, routineId)
                .putString(RoutineReminderScheduler.KEY_WORKOUT_DATE, appToday.toString())
                .putString(RoutineReminderScheduler.KEY_TEMPLATE_ID, pushId)
                .build();
        RoutineReminderWorker worker = TestWorkerBuilder.from(
                testApp, RoutineReminderWorker.class, Executors.newSingleThreadExecutor())
                .setInputData(input)
                .build();
        assertEquals(ListenableWorker.Result.success(), worker.doWork());

        NotificationManager nm = ContextCompat.getSystemService(
                testApp, NotificationManager.class);
        assertNotNull(nm);
        assertTrue("worker must suppress notification when global reminders switch is OFF",
                Shadows.shadowOf(nm).getAllNotifications().isEmpty());
    }

    @Test
    public void corruptActiveRoutineWithRemindersEnabledCancelsWorkAndDoesNotBlockFinishOrDelete()
            throws Exception {
        String pushId = createTemplate(app, "Push Corrompido");

        RoutineEntity corrupt = new RoutineEntity();
        corrupt.id = "corrupt-sched-1";
        corrupt.ownerUserId = app.users.requireCurrentUserId();
        corrupt.name = "Corrompida";
        corrupt.kind = RoutineKind.WEEKLY;
        corrupt.anchorDate = "bad-date";
        corrupt.isActive = true;
        corrupt.reminderEnabled = true;
        corrupt.createdAt = clock.millis();
        corrupt.updatedAt = clock.millis();
        database.routineDao().insertRoutine(corrupt);

        int cancelsBefore = gateway.cancelCount;
        app.routineReminders.refreshSync();
        assertEquals(0, gateway.scheduleCount);
        assertEquals(cancelsBefore + 1, gateway.cancelCount);

        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(pushId, sessionId::set, this::fail);
        assertNotNull(sessionId.get());
        completeAndFinish(app, sessionId.get());

        AtomicReference<Boolean> deleted = new AtomicReference<>();
        app.history.delete(sessionId.get(), deleted::set, this::fail);
        assertTrue(Boolean.TRUE.equals(deleted.get()));
    }

    // ------------------------------------------------------------------ helpers

    private String saveCycleRoutine(AppContainer target, String pushId, String pullId,
                                    LocalDate anchor, RoutineReminderConfig config) {
        return saveCycleRoutineWithLabels(target, pushId, pullId, anchor, "Push", config);
    }

    private String saveCycleRoutineWithLabels(AppContainer target, String pushId, String pullId,
                                              LocalDate anchor, @Nullable String pushLabel,
                                              RoutineReminderConfig config) {
        AtomicReference<String> id = new AtomicReference<>();
        target.routines.saveRoutine(null, "Ciclo PP", RoutineKind.CYCLE, anchor,
                Arrays.asList(
                        RoutineSlot.workout(0, pushId, pushLabel),
                        RoutineSlot.rest(1, "Descanso"),
                        RoutineSlot.workout(2, pullId, "Pull")),
                config, true, id::set, this::fail);
        assertNotNull(id.get());
        return id.get();
    }

    private String createTemplate(AppContainer target, String name) throws Exception {
        String exerciseId = null;
        for (ExerciseSummary summary : LiveDataTestUtil.getOrAwaitValue(
                target.exercises.observeLibrary(ExerciseFilter.none()))) {
            if ("Supino reto com barra".equals(summary.name())) {
                exerciseId = summary.id();
                break;
            }
        }
        assertNotNull(exerciseId);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        target.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, this::fail);
        TemplateDraft draft = TemplateDraft.newTemplate(target.ids);
        draft.rename(name);
        draft.addExercises(refs.get(), new TemplateDefaults(1, RepRange.exactly(10), 40, 90));
        AtomicReference<String> id = new AtomicReference<>();
        target.templates.save(draft, id::set, this::fail);
        return id.get();
    }

    private void completeAndFinish(AppContainer target, String sessionId) {
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        target.activeSessions.loadSession(sessionId, session::set, this::fail);
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            target.activeSessions.confirmSet(sessionId, set.id(),
                    new SetValues(Weight.of(40, WeightUnit.KILOGRAM), 10, null, null, null),
                    () -> { }, this::fail);
        }
        target.activeSessions.finish(sessionId, summary -> { }, this::fail);
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
