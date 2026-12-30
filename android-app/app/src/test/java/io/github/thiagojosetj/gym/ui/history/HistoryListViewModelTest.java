package io.github.thiagojosetj.gym.ui.history;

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
import io.github.thiagojosetj.gym.data.repository.HistoryRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class HistoryListViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private HistoryListViewModel viewModel;
    private String sessionId;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();

        String exerciseId = null;
        for (ExerciseSummary summary
                : LiveDataTestUtil.getOrAwaitValue(app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if ("Supino reto com barra".equals(summary.name())) {
                exerciseId = summary.id();
                break;
            }
        }
        assertNotNull(exerciseId);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, this::fail);
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Treino Hist");
        draft.addExercises(refs.get(), new TemplateDefaults(1, RepRange.exactly(10), 40, 60));
        AtomicReference<String> tplRef = new AtomicReference<>();
        app.templates.save(draft, tplRef::set, this::fail);

        AtomicReference<String> sessRef = new AtomicReference<>();
        app.activeSessions.startFromTemplate(tplRef.get(), sessRef::set, this::fail);
        sessionId = sessRef.get();
        app.activeSessions.finish(sessionId, ignored -> {
        }, this::fail);

        queue = new ArrayList<>();
        AppExecutors queuedExecutors = new AppExecutors(queue::add, Runnable::run);
        RoutineReminderScheduler queuedReminders = new RoutineReminderScheduler(
                database, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC,
                queuedExecutors, RoutineReminderScheduler.noOpGateway());
        HistoryRepository queuedHistory = new HistoryRepository(
                database, app.personalRecords, app.achievements, queuedReminders,
                queuedExecutors, TestContainers.FIXED_CLOCK);
        viewModel = new HistoryListViewModel(queuedHistory, TestContainers.FIXED_CLOCK, ZoneOffset.UTC);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void ignoresDoubleTapDeleteAndReleasesAfterRemovalOrFailure() {
        List<Event<Boolean>> failures = new ArrayList<>();
        viewModel.failures().observeForever(failures::add);

        // Double-tap delete queues only one removal and avoids a false failure from the second call.
        viewModel.delete(sessionId);
        viewModel.delete(sessionId);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertTrue(failures.isEmpty());

        // Lock is released: deleting a missing session runs and reports failure, then releases again.
        viewModel.delete("missing-session");
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertEquals(1, failures.size());

        viewModel.delete("missing-session-2");
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertEquals(2, failures.size());
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
