package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.routine.AdherenceMetrics;
import io.github.thiagojosetj.gym.domain.routine.PlannedDay;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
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

/**
 * Persistence, activation exclusivity, append-only adjustment transactions, adherence/consistency
 * calculation, and user isolation for {@link RoutineRepository} (PRODUCT_SPEC §12).
 */
@RunWith(AndroidJUnit4.class)
public class RoutineRepositoryTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private MutableClock clock;
    private AppContainer app;
    private LocalDate monday;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        // 2026-09-21 is a Monday.
        clock = MutableClock.at("2026-09-21T06:00:00Z");
        app = TestContainers.create(context, database, clock);
        app.start();
        monday = LocalDate.of(2026, 9, 21);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void saveEditActivateAndSoftDeleteMarkPendingAndPreserveExclusivity() throws Exception {
        String pushId = createTemplate("Push A");
        String pullId = createTemplate("Pull A");

        RoutineReminderConfig reminder = new RoutineReminderConfig(true, LocalTime.of(7, 30), 15);
        String firstId = saveRoutine(null, "Semanal 1", RoutineKind.WEEKLY, monday,
                weeklySlotsWithWorkouts(pushId, pullId), reminder, true);

        RoutineEntity storedFirst = database.routineDao().findById(firstId);
        assertNotNull(storedFirst);
        assertTrue(storedFirst.isActive);
        assertEquals(SyncStatus.PENDING, storedFirst.syncStatus);

        // Saving a second routine with activate=true must deactivate the first atomically.
        String secondId = saveRoutine(null, "Ciclo ABC", RoutineKind.CYCLE, monday,
                Arrays.asList(
                        RoutineSlot.workout(0, pushId, "Push"),
                        RoutineSlot.rest(1, "Descanso"),
                        RoutineSlot.workout(2, pullId, "Pull")),
                reminder, true);

        RoutineEntity firstAfter = database.routineDao().findById(firstId);
        RoutineEntity secondAfter = database.routineDao().findById(secondId);
        assertNotNull(firstAfter);
        assertNotNull(secondAfter);
        assertFalse("activating second routine must deactivate first", firstAfter.isActive);
        assertEquals(SyncStatus.PENDING, firstAfter.syncStatus);
        assertTrue(secondAfter.isActive);

        // Simulate prior sync then edit slots/name -> must flip back to PENDING.
        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE routine SET sync_status = 'SYNCED' WHERE id = '" + secondId + "'");
        saveRoutine(secondId, "Ciclo Atualizado", RoutineKind.CYCLE, monday,
                Arrays.asList(
                        RoutineSlot.workout(0, pushId, "Push"),
                        RoutineSlot.workout(1, pullId, "Pull")),
                new RoutineReminderConfig(false, LocalTime.of(8, 0), 0), true);

        RoutineEntity edited = database.routineDao().findById(secondId);
        assertNotNull(edited);
        assertEquals("Ciclo Atualizado", edited.name);
        assertEquals(SyncStatus.PENDING, edited.syncStatus);
        assertEquals(2, database.routineDao().findSlots(secondId).size());

        // Soft-delete hides it from observeRoutines and active routine reads.
        AtomicReference<Boolean> deleted = new AtomicReference<>();
        app.routines.deleteRoutine(secondId, deleted::set, this::fail);
        assertTrue(Boolean.TRUE.equals(deleted.get()));
        assertNull(database.routineDao().findById(secondId));
        assertNull(database.routineDao().findActive());
        List<RoutineRepository.SavedRoutine> list = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeRoutines());
        assertEquals(1, list.size());
        assertEquals(firstId, list.get(0).routine().id());
    }

    @Test
    public void recordAdjustmentRejectsInvalidShiftsAndSkipsViaDomainEngine() throws Exception {
        String pushId = createTemplate("Push A");
        String pullId = createTemplate("Pull A");
        RoutineReminderConfig reminder = new RoutineReminderConfig(false, LocalTime.of(7, 0), 0);
        String weeklyId = saveRoutine(null, "Semanal", RoutineKind.WEEKLY, monday,
                weeklySlotsWithWorkouts(pushId, pullId), reminder, true);

        // Weekly schedules never slide (PRODUCT_SPEC §12.1).
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.recordAdjustment(weeklyId,
                RoutineAdjustment.shift(app.ids.newId(), monday, 1, clock.millis()),
                () -> { }, error::set);
        assertNotNull("WEEKLY routine must reject SHIFT adjustment", error.get());
        assertTrue(database.routineDao().findAdjustments(weeklyId).isEmpty());

        // Cyclic rest day rejects SKIP.
        String cycleId = saveRoutine(null, "Ciclo", RoutineKind.CYCLE, monday,
                Arrays.asList(
                        RoutineSlot.rest(0, "Descanso"),
                        RoutineSlot.workout(1, pushId, "Push")),
                reminder, true);
        error.set(null);
        app.routines.recordAdjustment(cycleId,
                RoutineAdjustment.skip(app.ids.newId(), monday, clock.millis()),
                () -> { }, error::set);
        assertNotNull("Rest day must reject SKIP adjustment", error.get());

        // Postponing cycle from Monday (+1) puts Push on Tuesday instead of rest!
        app.routines.recordAdjustment(cycleId,
                RoutineAdjustment.shift(app.ids.newId(), monday, 1, clock.millis()),
                () -> { }, this::fail);
        assertEquals(1, database.routineDao().findAdjustments(cycleId).size());

        RoutineRepository.HomeDashboard dashboard = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        assertNotNull(dashboard.nextWorkout());
        assertEquals(PlannedDay.DayKind.RESCHEDULED_REST, dashboard.nextWorkout().todayPlan().kind());
        assertEquals(monday.plusDays(2), dashboard.nextWorkout().nextWorkout().date());
    }

    @Test
    public void advanceAndStartLinksSessionAndRollsBackShiftIfSessionAlreadyActive() throws Exception {
        String pushId = createTemplate("Push A");
        String pullId = createTemplate("Pull A");
        RoutineReminderConfig reminder = new RoutineReminderConfig(false, LocalTime.of(7, 0), 0);
        String cycleId = saveRoutine(null, "Ciclo", RoutineKind.CYCLE, monday,
                Arrays.asList(
                        RoutineSlot.rest(0, "Descanso"),
                        RoutineSlot.workout(1, pushId, "Push"),
                        RoutineSlot.workout(2, pullId, "Pull")),
                reminder, true);

        // Start a standalone workout first: advanceAndStart MUST roll back SHIFT when active exists.
        AtomicReference<String> blockerSession = new AtomicReference<>();
        app.activeSessions.startFromTemplate(pullId, blockerSession::set, this::fail);
        assertNotNull(blockerSession.get());

        AtomicReference<Throwable> advanceError = new AtomicReference<>();
        app.routines.advanceAndStart(cycleId, monday, 1, pushId, id -> { }, advanceError::set);
        assertNotNull("active session must block advanceAndStart", advanceError.get());
        assertTrue("SHIFT adjustment must roll back when start fails",
                database.routineDao().findAdjustments(cycleId).isEmpty());

        // Discard blocker, then advanceAndStart succeeds and links session to (cycleId, monday).
        AtomicReference<Boolean> discarded = new AtomicReference<>(false);
        app.activeSessions.discard(blockerSession.get(), () -> discarded.set(true), this::fail);
        assertTrue(discarded.get());

        AtomicReference<String> startedId = new AtomicReference<>();
        app.routines.advanceAndStart(cycleId, monday, 1, pushId, startedId::set, this::fail);
        assertNotNull(startedId.get());

        WorkoutSessionEntity entity = database.sessionDao().findSession(startedId.get());
        assertNotNull(entity);
        assertEquals(cycleId, entity.routineId);
        assertEquals(monday.toString(), entity.routineDate);
        assertEquals(1, database.routineDao().findAdjustments(cycleId).size());

        completeAndFinish(startedId.get());
        RoutineRepository.HomeDashboard dashboard = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        assertNotNull(dashboard.nextWorkout());
        assertEquals(PlannedDay.DayStatus.COMPLETED, dashboard.nextWorkout().todayPlan().status());
        assertEquals(1, dashboard.consistency().totalSessions());
        assertEquals(1, dashboard.adherence().completedWorkouts());
    }

    @Test
    public void substituteAndStartExtraSessionOnRestDayAndSkipReflectHonestAdherenceMetrics()
            throws Exception {
        String pushId = createTemplate("Push A");
        String pullId = createTemplate("Pull A");
        String cycleId = saveRoutine(null, "Ciclo", RoutineKind.CYCLE, monday,
                Arrays.asList(
                        RoutineSlot.workout(0, pushId, "Push"),
                        RoutineSlot.rest(1, "Descanso"),
                        RoutineSlot.workout(2, pullId, "Pull")),
                new RoutineReminderConfig(false, LocalTime.of(7, 0), 0), true);

        // Day 0 (Monday) with zero decided days has null adherence percentages (no invented 0%/100%).
        RoutineRepository.HomeDashboard initial = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        assertNull(initial.adherence().adherencePercent());
        assertNull(initial.adherence().workoutAdherencePercent());

        // Substitute Monday's Push with Pull and finish it.
        AtomicReference<String> subSessionId = new AtomicReference<>();
        app.routines.substituteAndStart(cycleId, monday, pullId, subSessionId::set, this::fail);
        assertNotNull(subSessionId.get());
        List<RoutineAdjustment> adjustments = RoutineMapper.toAdjustments(
                database.routineDao().findAdjustments(cycleId));
        assertEquals(1, adjustments.size());
        assertEquals(RoutineAdjustment.Kind.SUBSTITUTE, adjustments.get(0).kind());
        assertEquals(subSessionId.get(), adjustments.get(0).sessionId());
        completeAndFinish(subSessionId.get());

        // Tuesday (Day 1) is planned REST: doing a standalone workout counts as extra without hurting adherence (Q3).
        clock.advanceDays(1);
        AtomicReference<String> extraId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(pushId, extraId::set, this::fail);
        completeAndFinish(extraId.get());

        // Wednesday (Day 2) is Pull: SKIP it -> breaks adherence (Q2).
        clock.advanceDays(1);
        LocalDate wednesday = monday.plusDays(2);
        app.routines.recordAdjustment(cycleId,
                RoutineAdjustment.skip(app.ids.newId(), wednesday, clock.millis()),
                () -> { }, this::fail);

        RoutineRepository.HomeDashboard wednesdayDash = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        // Trained Monday + Tuesday and skipped Wednesday -> current day streak is 2.
        assertEquals(2, wednesdayDash.consistency().currentDayStreak());
        assertEquals(1, wednesdayDash.adherence().completedWorkouts());
        assertEquals(1, wednesdayDash.adherence().honoredRestDays());
        assertEquals(1, wednesdayDash.adherence().extraSessions());
        assertEquals(1, wednesdayDash.adherence().skippedWorkouts());
        assertEquals(0, wednesdayDash.adherence().currentStreakDays());
        // 2 adherent days (Mon + Tue) out of 3 decided days = 67%.
        assertEquals(Integer.valueOf(67), wednesdayDash.adherence().adherencePercent());
    }

    @Test
    public void routinesAreIsolatedByOwnerUserId() throws Exception {
        String pushId = createTemplate("Push A");
        String pullId = createTemplate("Pull A");
        saveRoutine(null, "Minha Rotina", RoutineKind.WEEKLY, monday,
                weeklySlotsWithWorkouts(pushId, pullId),
                new RoutineReminderConfig(false, LocalTime.of(7, 0), 0), true);
        assertFalse(LiveDataTestUtil.getOrAwaitValue(app.routines.observeRoutines()).isEmpty());

        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO user_profile (id, is_local, created_at, updated_at)"
                        + " VALUES ('other-user', 1, 0, 0)");
        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = 'other-user'"
                        + " WHERE meta_key = 'current_user_id'");

        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.routines.observeRoutines()).isEmpty());
        RoutineRepository.HomeDashboard otherDash = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        assertNull(otherDash.activeRoutine());
    }

    @Test
    public void corruptActiveRoutinePreservesHomeConsistencyGoalAndTemplates() throws Exception {
        String pushId = createTemplate("Push Casa");
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(pushId, sessionId::set, this::fail);
        completeAndFinish(sessionId.get());

        AtomicReference<String> goalId = new AtomicReference<>();
        app.goals.saveWeeklyGoal(3, monday, null, goalId::set, this::fail);
        assertNotNull(goalId.get());

        RoutineEntity corrupt = new RoutineEntity();
        corrupt.id = "corrupt-home-1";
        corrupt.ownerUserId = app.users.requireCurrentUserId();
        corrupt.name = "Corrompida";
        corrupt.kind = RoutineKind.WEEKLY;
        corrupt.anchorDate = "bad-date";
        corrupt.isActive = true;
        corrupt.createdAt = clock.millis();
        corrupt.updatedAt = clock.millis();
        database.routineDao().insertRoutine(corrupt);

        RoutineRepository.HomeDashboard dash = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        assertNull(dash.activeRoutine());
        assertNull(dash.nextWorkout());
        assertEquals(AdherenceMetrics.NONE, dash.adherence());
        assertEquals(1, dash.consistency().totalSessions());
        assertNotNull(dash.activeGoal());
        assertNotNull(dash.goalProgress());
        assertEquals(1, dash.goalProgress().sessionsInCurrentWeek());
        assertEquals(3, dash.goalProgress().targetSessionsPerWeek());
        assertTrue(dash.templateNames().containsKey(pushId));
    }

    @Test
    public void corruptRoutineInListIsSkippedWithoutHidingValidRoutines() throws Exception {
        String pushId = createTemplate("Push Lista");
        String pullId = createTemplate("Pull Lista");
        String validId = saveRoutine(null, "Rotina Valida", RoutineKind.WEEKLY, monday,
                weeklySlotsWithWorkouts(pushId, pullId),
                new RoutineReminderConfig(false, LocalTime.of(7, 0), 0), false);

        RoutineEntity corrupt = new RoutineEntity();
        corrupt.id = "corrupt-list-1";
        corrupt.ownerUserId = app.users.requireCurrentUserId();
        corrupt.name = "Corrompida Lista";
        corrupt.kind = RoutineKind.WEEKLY;
        corrupt.anchorDate = "bad-date";
        corrupt.isActive = false;
        corrupt.createdAt = clock.millis();
        corrupt.updatedAt = clock.millis();
        database.routineDao().insertRoutine(corrupt);

        List<RoutineRepository.SavedRoutine> list = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeRoutines());
        assertEquals(1, list.size());
        assertEquals(validId, list.get(0).routine().id());
    }

    // ------------------------------------------------------------------ helpers

    private List<RoutineSlot> weeklySlotsWithWorkouts(String pushId, String pullId) {
        List<RoutineSlot> slots = new ArrayList<>(7);
        slots.add(RoutineSlot.workout(0, pushId, "Push"));
        slots.add(RoutineSlot.rest(1, "Descanso"));
        slots.add(RoutineSlot.workout(2, pullId, "Pull"));
        slots.add(RoutineSlot.rest(3, "Descanso"));
        slots.add(RoutineSlot.workout(4, pushId, "Push"));
        slots.add(RoutineSlot.rest(5, "Descanso"));
        slots.add(RoutineSlot.rest(6, "Descanso"));
        return slots;
    }

    private String saveRoutine(String id, String name, RoutineKind kind, LocalDate anchorDate,
                               List<RoutineSlot> slots, RoutineReminderConfig reminder,
                               boolean activate) {
        AtomicReference<String> savedId = new AtomicReference<>();
        app.routines.saveRoutine(id, name, kind, anchorDate, slots, reminder, activate,
                savedId::set, this::fail);
        assertNotNull(savedId.get());
        return savedId.get();
    }

    private String createTemplate(String name) throws Exception {
        String exerciseId = null;
        for (ExerciseSummary summary : LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if ("Supino reto com barra".equals(summary.name())) {
                exerciseId = summary.id();
                break;
            }
        }
        assertNotNull(exerciseId);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, this::fail);
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename(name);
        draft.addExercises(refs.get(), new TemplateDefaults(1, RepRange.exactly(10), 40, 90));
        AtomicReference<String> id = new AtomicReference<>();
        app.templates.save(draft, id::set, this::fail);
        return id.get();
    }

    private void completeAndFinish(String sessionId) {
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId, session::set, this::fail);
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            app.activeSessions.confirmSet(sessionId, set.id(),
                    new SetValues(Weight.of(40, WeightUnit.KILOGRAM), 10, null, null, null),
                    () -> { }, this::fail);
        }
        app.activeSessions.finish(sessionId, summary -> { }, this::fail);
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
