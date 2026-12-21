package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.routine.*;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class RoutineRepositoryTest {
    @Rule public InstantTaskExecutorRule instant = new InstantTaskExecutorRule();
    private AppDatabase db;
    private AppContainer app;

    @Before public void setUp() {
        db = TestContainers.inMemoryDatabase();
        app = TestContainers.create(db);
        app.start();
        db.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin, created_at, updated_at, sync_status)"
                        + " VALUES ('tpl', (SELECT meta_value FROM app_metadata WHERE meta_key = 'current_user_id'),"
                        + " 'Push', 0, 'CREATED', 0, 0, 'PENDING')");
    }

    @After public void tearDown() { db.close(); }

    private Routine routine() {
        return new Routine("r-1", "Cycle", RoutineKind.CYCLE, LocalDate.of(2026, 9, 21),
                Collections.singletonList(RoutineSlot.workout(0, "tpl", null)));
    }

    private RoutineReminderConfig reminder() {
        return new RoutineReminderConfig(true, LocalTime.of(18, 0), 15);
    }

    private void fail(Throwable error) { throw new AssertionError(error); }

    @Test public void savesAndArchivesWithoutRewritingAdjustments() {
        app.routines.save(routine(), new WeeklyGoal("g-1", 3, LocalDate.of(2026, 9, 21), null),
                reminder(), () -> {}, this::fail);
        RoutineAdjustment skip = RoutineAdjustment.skip("a-1", LocalDate.of(2026, 9, 22), 10);
        app.routines.adjust("r-1", skip, () -> {}, this::fail);
        RoutineRepository.Snapshot snapshot = app.routines.readSnapshot();
        assertEquals(routine(), snapshot.routine());
        assertEquals(Collections.singletonList(skip), snapshot.adjustments());
        assertEquals(3, snapshot.goal().targetSessionsPerWeek());
        assertEquals(reminder(), snapshot.reminder());
        app.routines.deactivate("r-1", () -> {}, this::fail);
        assertNull(app.routines.readSnapshot().routine());
        assertEquals(1, db.routineDao().adjustments("r-1").size());
    }

    @Test public void otherUserCannotReadOrChangeRoutine() {
        app.routines.save(routine(), null, reminder(), () -> {}, this::fail);
        db.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = 'another-user' WHERE meta_key = 'current_user_id'");
        assertNull(app.routines.readSnapshot().routine());
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.deactivate("r-1", () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
    }

    @Test public void refusesForeignTemplatesAndKeepsPreviousRoutine() {
        app.routines.save(routine(), null, reminder(), () -> {}, this::fail);
        Routine invalid = new Routine("r-2", "Other", RoutineKind.CYCLE, LocalDate.of(2026, 9, 21),
                Collections.singletonList(RoutineSlot.workout(0, "foreign", null)));
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.save(invalid, null, reminder(), () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        assertTrue(app.routines.readSnapshot().routine().id().equals("r-1"));
    }

    @Test public void startsOnlyTodaysPendingWorkout() {
        app.routines.save(routine(), null, reminder(), () -> {}, this::fail);
        LocalDate today = LocalDate.of(2026, 9, 21);
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.start("r-1", today.plusDays(1), "tpl",
                id -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        app.routines.adjust("r-1", RoutineAdjustment.skip("skip", today, 1), () -> {}, this::fail);
        error.set(null);
        app.routines.start("r-1", today, "tpl", id -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
    }

    @Test public void anExtraCannotBecomeThePlannedWorkoutWhileConfirmationIsOpen() {
        app.routines.save(routine(), null, reminder(), () -> {}, this::fail);
        LocalDate today = LocalDate.of(2026, 9, 21);
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.startExtra("r-1", today, "tpl", id -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        error.set(null);
        app.routines.startExtra("r-1", today.minusDays(1), "tpl", id -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        assertEquals(0, db.sessionDao().countActive());
    }

    @Test public void completedPlanCannotStartAgain() {
        app.routines.save(routine(), null, reminder(), () -> {}, this::fail);
        LocalDate today = LocalDate.of(2026, 9, 21);
        AtomicReference<String> session = new AtomicReference<>();
        app.routines.start("r-1", today, "tpl", session::set, this::fail);
        assertNotNull(session.get());
        app.activeSessions.finish(session.get(), summary -> {}, this::fail);
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.start("r-1", today, "tpl", id -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
    }

    @Test public void adjustmentRevalidatesCompletedAndInProgressWorkoutsOnDisk() {
        app.routines.save(routine(), null, reminder(), () -> {}, this::fail);
        LocalDate today = LocalDate.of(2026, 9, 21);
        AtomicReference<String> session = new AtomicReference<>();
        app.routines.start("r-1", today, "tpl", session::set, this::fail);
        assertNotNull(session.get());
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.adjust("r-1", RoutineAdjustment.skip("while-active", today, 1),
                () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        assertTrue(app.routines.readSnapshot().adjustments().isEmpty());

        app.activeSessions.finish(session.get(), summary -> {}, this::fail);
        error.set(null);
        app.routines.adjust("r-1", RoutineAdjustment.shift("after-finish", today, 1, 2),
                () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        assertTrue(app.routines.readSnapshot().adjustments().isEmpty());
        RoutineAdjustment tomorrow = RoutineAdjustment.shift("future", today.plusDays(1), 1, 3);
        app.routines.adjust("r-1", tomorrow, () -> {}, this::fail);
        RoutineRepository.Snapshot snapshot = app.routines.readSnapshot();
        assertEquals(Collections.singletonList(tomorrow), snapshot.adjustments());
        assertEquals(PlannedDay.DayStatus.COMPLETED, RoutineEngine.dayAt(snapshot.routine(),
                snapshot.adjustments(), snapshot.sessions(), today, today).status());
    }

    @Test public void aSkippedWorkoutCannotBeRewrittenButTomorrowCanShift() {
        app.routines.save(routine(), null, reminder(), () -> {}, this::fail);
        LocalDate today = LocalDate.of(2026, 9, 21);
        RoutineAdjustment skip = RoutineAdjustment.skip("skip", today, 1);
        app.routines.adjust("r-1", skip, () -> {}, this::fail);
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.routines.adjust("r-1", RoutineAdjustment.shift("bad-shift", today, 1, 2),
                () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        RoutineAdjustment tomorrow = RoutineAdjustment.shift("future", today.plusDays(1), 1, 3);
        app.routines.adjust("r-1", tomorrow, () -> {}, this::fail);
        RoutineRepository.Snapshot snapshot = app.routines.readSnapshot();
        assertEquals(PlannedDay.DayStatus.SKIPPED, RoutineEngine.dayAt(snapshot.routine(),
                snapshot.adjustments(), snapshot.sessions(), today, today).status());
        assertEquals(2, snapshot.adjustments().size());
    }
}
