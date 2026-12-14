package io.github.thiagojosetj.gym.ui.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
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
import org.robolectric.annotation.Config;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ActiveSessionViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private Context context;
    private AppDatabase database;
    private AppContainer app;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void preservesTypedDraftWhenConfirmSetFails() throws Exception {
        String sessionId = startSession("Supino reto com barra");
        ActiveSessionViewModel vm = new ActiveSessionViewModel(
                app.activeSessions, app.techniques, app.history, app.settings,
                TestContainers.FIXED_CLOCK, context.getResources(), sessionId);

        List<Event<ActiveSessionViewModel.SessionEvent>> receivedEvents = new ArrayList<>();
        vm.events().observeForever(receivedEvents::add);
        vm.rows().observeForever(ignored -> { });
        ActiveSession current = LiveDataTestUtil.getOrAwaitValue(vm.session());
        SessionExercise bench = current.exercises().get(0);
        String setId = bench.sets().get(0).id();

        vm.onWeightTyped(setId, "82.5");
        vm.onRepsTyped(setId, "9");

        // Force confirmSet persistence to fail via SQLite trigger while keeping the session live.
        database.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER fail_set_confirm BEFORE UPDATE OF status ON set_log"
                        + " WHEN NEW.status = 'COMPLETED'"
                        + " BEGIN SELECT RAISE(ABORT, 'simulated disk error'); END;");

        vm.confirmSet(setId);

        assertEquals(1, receivedEvents.size());
        assertEquals(ActiveSessionViewModel.SessionEvent.ACTION_FAILED,
                receivedEvents.get(0).peek());

        // Trigger row rebuild to verify typed values stayed intact in memory after confirm failure.
        vm.toggleCollapsed(bench.id());
        vm.toggleCollapsed(bench.id());
        SessionRow.SetRow row = findSetRow(vm.rows().getValue(), setId);
        assertNotNull(row);
        assertEquals("82.5", row.weightText());
        assertEquals("9", row.repsText());
    }

    @Test
    public void ignoresDoubleTapOnFinishWhileFirstFinishIsInFlight() throws Exception {
        String sessionId = startSession("Supino reto com barra");
        List<Runnable> queue = new ArrayList<>();
        ActiveSessionRepository queuedRepo = new ActiveSessionRepository(
                database,
                app.users,
                app.personalRecords,
                app.achievements,
                app.routineReminders,
                app.syncScheduler,
                new AppExecutors(queue::add, Runnable::run),
                TestContainers.FIXED_CLOCK,
                () -> ZoneOffset.UTC,
                app.ids);

        ActiveSessionViewModel vm = new ActiveSessionViewModel(
                queuedRepo, app.techniques, app.history, app.settings,
                TestContainers.FIXED_CLOCK, context.getResources(), sessionId);
        List<Event<ActiveSessionViewModel.SessionEvent>> receivedEvents = new ArrayList<>();
        vm.events().observeForever(receivedEvents::add);
        LiveDataTestUtil.getOrAwaitValue(vm.session());
        assertTrue(queue.isEmpty());

        vm.finish();
        vm.finish();
        assertEquals("Second tap while finish is in flight must be ignored", 1, queue.size());

        queue.remove(0).run();
        assertEquals(1, receivedEvents.size());
        assertEquals(ActiveSessionViewModel.SessionEvent.FINISHED, receivedEvents.get(0).peek());
        assertNotNull(vm.summary());

        vm.finish();
        assertTrue("Tap after finish completed must also be ignored", queue.isEmpty());
    }

    private String startSession(String exerciseName) throws Exception {
        ExerciseSummary match = null;
        for (ExerciseSummary s : LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (exerciseName.equals(s.name())) {
                match = s;
                break;
            }
        }
        assertNotNull(match);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(match.id()), refs::set,
                err -> { throw new AssertionError(err); });
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Treino Teste");
        draft.addExercises(refs.get(), new TemplateDefaults(2, RepRange.exactly(10), 40, 60));
        AtomicReference<String> templateId = new AtomicReference<>();
        app.templates.save(draft, templateId::set, err -> { throw new AssertionError(err); });
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId.get(), sessionId::set,
                err -> { throw new AssertionError(err); });
        assertNotNull(sessionId.get());
        return sessionId.get();
    }

    private static SessionRow.SetRow findSetRow(List<SessionRow> rows, String setId) {
        if (rows == null) {
            return null;
        }
        for (SessionRow row : rows) {
            if (row instanceof SessionRow.SetRow setRow && setId.equals(setRow.id())) {
                return setRow;
            }
        }
        return null;
    }
}
