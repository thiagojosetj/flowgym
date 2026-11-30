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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.WeeklyGoal;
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
 * Persistence, validation, dashboard evaluation, and user isolation for {@link GoalRepository}
 * (PRODUCT_SPEC ROU-05).
 */
@RunWith(AndroidJUnit4.class)
public class GoalRepositoryTest {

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
        clock = MutableClock.at("2026-09-21T10:00:00Z");
        app = TestContainers.create(context, database, clock);
        app.start();
        monday = LocalDate.of(2026, 9, 21);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void saveReplaceClearAndDashboardProgressTrackWeeklySessions() throws Exception {
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.goals.saveWeeklyGoal(0, monday, null, id -> { }, error::set);
        assertNotNull("target < 1 must be rejected", error.get());

        String firstId = saveGoal(3, monday, null);
        GoalEntity firstEntity = database.goalDao().findActiveByKind(GoalKind.SESSIONS_PER_WEEK);
        assertNotNull(firstEntity);
        assertEquals(firstId, firstEntity.id);
        assertEquals(SyncStatus.PENDING, firstEntity.syncStatus);

        // Saving a replacement goal deactivates the prior one atomically.
        String secondId = saveGoal(2, monday, null);
        List<GoalEntity> all = database.goalDao().findAll();
        assertEquals(2, all.size());
        assertEquals(secondId, database.goalDao().findActiveByKind(GoalKind.SESSIONS_PER_WEEK).id);

        String tpl = createTemplate("Treino Meta");
        performWorkout(tpl);
        clock.advanceDays(2);
        performWorkout(tpl);

        RoutineRepository.HomeDashboard dash = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        assertNotNull(dash.activeGoal());
        assertNotNull(dash.goalProgress());
        assertEquals(2, dash.goalProgress().sessionsInCurrentWeek());
        assertEquals(2, dash.goalProgress().targetSessionsPerWeek());
        assertTrue(dash.goalProgress().currentWeekMet());
        assertEquals(1, dash.goalProgress().currentWeekStreak());

        AtomicReference<Boolean> cleared = new AtomicReference<>(false);
        app.goals.clearActiveWeeklyGoal(() -> cleared.set(true), this::fail);
        assertTrue(cleared.get());
        assertNull(LiveDataTestUtil.getOrAwaitValue(app.goals.observeActiveWeeklyGoal()));
        RoutineRepository.HomeDashboard afterClear = LiveDataTestUtil.getOrAwaitValue(
                app.routines.observeHomeDashboard());
        assertNull(afterClear.activeGoal());
        assertNull(afterClear.goalProgress());
    }

    @Test
    public void goalsAreIsolatedByOwnerUserId() throws Exception {
        saveGoal(4, monday, null);
        WeeklyGoal current = LiveDataTestUtil.getOrAwaitValue(app.goals.observeActiveWeeklyGoal());
        assertNotNull(current);
        assertEquals(4, current.targetSessionsPerWeek());

        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO user_profile (id, is_local, created_at, updated_at)"
                        + " VALUES ('other-user', 1, 0, 0)");
        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = 'other-user'"
                        + " WHERE meta_key = 'current_user_id'");

        assertNull(LiveDataTestUtil.getOrAwaitValue(app.goals.observeActiveWeeklyGoal()));
        assertFalse(database.goalDao().findAll().size() > 0);
    }

    private String saveGoal(int target, LocalDate startsOn, LocalDate endsOn) {
        AtomicReference<String> id = new AtomicReference<>();
        app.goals.saveWeeklyGoal(target, startsOn, endsOn, id::set, this::fail);
        assertNotNull(id.get());
        return id.get();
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

    private void performWorkout(String templateId) {
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId, sessionId::set, this::fail);
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set, this::fail);
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            app.activeSessions.confirmSet(sessionId.get(), set.id(),
                    new SetValues(Weight.of(40, WeightUnit.KILOGRAM), 10, null, null, null),
                    () -> { }, this::fail);
        }
        app.activeSessions.finish(sessionId.get(), summary -> { }, this::fail);
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
