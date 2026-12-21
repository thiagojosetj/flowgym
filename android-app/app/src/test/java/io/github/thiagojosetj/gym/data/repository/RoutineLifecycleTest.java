package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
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
import io.github.thiagojosetj.gym.domain.routine.*;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class RoutineLifecycleTest {
    @Rule public InstantTaskExecutorRule instant = new InstantTaskExecutorRule();
    private final Context context = ApplicationProvider.getApplicationContext();
    private final String file = "reopen.db";
    private AppDatabase db;
    private static final LocalDate MONDAY = LocalDate.of(2026, 9, 21);

    private AppContainer open() {
        db = Room.databaseBuilder(context, AppDatabase.class, file)
                .allowMainThreadQueries()
                .setQueryExecutor(Runnable::run)
                .setTransactionExecutor(Runnable::run)
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3,
                        AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5,
                        AppDatabase.MIGRATION_5_6)
                .build();
        return TestContainers.create(db);
    }

    @After public void close() {
        if (db != null && db.isOpen()) db.close();
        context.deleteDatabase(file);
    }

    private void fail(Throwable error) { throw new AssertionError(error); }

    @Test public void historyAndGoalSurviveReopen() {
        AppContainer app = open();
        app.start();
        db.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO workout_template (id, owner_user_id, name, sort_order, origin, created_at, updated_at, sync_status)"
                        + " VALUES ('tpl', (SELECT meta_value FROM app_metadata WHERE meta_key = 'current_user_id'),"
                        + " 'Push', 0, 'CREATED', 0, 0, 'PENDING')");
        Routine cycle = new Routine("cycle", "Ciclo", RoutineKind.CYCLE, MONDAY,
                Arrays.asList(RoutineSlot.workout(0, "tpl", null), RoutineSlot.rest(1, null)));
        RoutineReminderConfig reminder = new RoutineReminderConfig(false, LocalTime.NOON, 0);
        app.routines.save(cycle, new WeeklyGoal("goal", 3, MONDAY, null), reminder,
                () -> {}, this::fail);
        AtomicReference<String> session = new AtomicReference<>();
        app.routines.start("cycle", MONDAY, "tpl", session::set, this::fail);
        assertNotNull(session.get());
        app.activeSessions.finish(session.get(), summary -> {}, this::fail);
        RoutineAdjustment shift = RoutineAdjustment.shift("shift", MONDAY.plusDays(2), 1, 1);
        app.routines.adjust("cycle", shift, () -> {}, this::fail);

        List<RoutineSlot> slots = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            slots.add(i == 0 ? RoutineSlot.workout(i, "tpl", null) : RoutineSlot.rest(i, null));
        }
        Routine weekly = new Routine("week", "Semana", RoutineKind.WEEKLY, MONDAY, slots);
        app.routines.save(weekly, null, reminder, () -> {}, this::fail);
        db.close();
        app = open();
        RoutineRepository.Snapshot snapshot = app.routines.readSnapshot();
        assertEquals(weekly, snapshot.routine());
        assertEquals("goal", snapshot.goal().id());
        assertEquals(3, snapshot.goal().targetSessionsPerWeek());
        assertEquals(shift, db.routineDao().adjustments("cycle").stream().map(a ->
                new RoutineAdjustment(a.id, RoutineAdjustment.Kind.valueOf(a.kind),
                        LocalDate.parse(a.effectiveDate), a.days, a.templateId, a.sessionId, a.createdAt))
                .findFirst().get());
        assertEquals(1, snapshot.sessions().size());
        RoutineSession saved = snapshot.sessions().get(0);
        assertEquals(session.get(), saved.sessionId());
        assertEquals("cycle", saved.routineId());
        assertEquals(MONDAY, saved.routineDate());
        PlannedDay oldDay = RoutineEngine.dayAt(cycle, Collections.singletonList(shift), snapshot.sessions(), MONDAY, MONDAY);
        assertEquals(PlannedDay.DayStatus.COMPLETED, oldDay.status());
        PlannedDay newDay = RoutineEngine.dayAt(weekly, Collections.emptyList(), snapshot.sessions(), MONDAY, MONDAY);
        assertEquals(PlannedDay.DayStatus.PENDING, newDay.status());
        assertEquals(1, newDay.extraSessionCount());
        assertFalse(newDay.status() == PlannedDay.DayStatus.COMPLETED);
        assertTrue(db.routineDao().active().isActive);
    }
}
