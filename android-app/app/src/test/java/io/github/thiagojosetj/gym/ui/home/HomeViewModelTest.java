package io.github.thiagojosetj.gym.ui.home;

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

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.GoalRepository;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class HomeViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private HomeViewModel viewModel;
    private String templateId;
    private String routineId;
    private LocalDate today;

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
        draft.rename("Treino A");
        draft.addExercises(refs.get(), new TemplateDefaults(3, RepRange.exactly(10), 40, 90));
        AtomicReference<String> tplRef = new AtomicReference<>();
        app.templates.save(draft, tplRef::set, this::fail);
        templateId = tplRef.get();

        today = TestContainers.FIXED_CLOCK.instant().atZone(ZoneOffset.UTC).toLocalDate();
        List<RoutineSlot> slots = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            slots.add(i == 0 ? RoutineSlot.workout(0, templateId, null) : RoutineSlot.rest(i, null));
        }
        AtomicReference<String> routineRef = new AtomicReference<>();
        app.routines.saveRoutine(null, "Rotina Ciclica", RoutineKind.CYCLE, today, slots,
                new RoutineReminderConfig(false, LocalTime.of(8, 0), 0), true, routineRef::set, this::fail);
        routineId = routineRef.get();

        queue = new ArrayList<>();
        AppExecutors queuedExecutors = new AppExecutors(queue::add, Runnable::run);
        RoutineReminderScheduler queuedReminders = new RoutineReminderScheduler(
                database, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC,
                queuedExecutors, RoutineReminderScheduler.noOpGateway());
        ActiveSessionRepository queuedSessions = new ActiveSessionRepository(
                database, app.users, app.personalRecords, app.achievements,
                queuedReminders, app.syncScheduler, queuedExecutors,
                TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC, app.ids);
        RoutineRepository queuedRoutines = new RoutineRepository(
                database, app.users, queuedSessions, queuedReminders,
                queuedExecutors, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC, app.ids);
        GoalRepository queuedGoals = new GoalRepository(
                database, app.users, queuedExecutors, TestContainers.FIXED_CLOCK, app.ids);

        viewModel = new HomeViewModel(
                app.templates, queuedSessions, queuedRoutines, queuedGoals,
                TestContainers.FIXED_CLOCK, ZoneOffset.UTC);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void blocksConcurrentActionsAndReleasesAfterSuccessOrActiveSessionConflict() {
        List<Event<String>> opened = new ArrayList<>();
        List<Event<Integer>> messages = new ArrayList<>();
        viewModel.openedSession().observeForever(opened::add);
        viewModel.message().observeForever(messages::add);

        // Double-tap startPlanned and concurrent startExtraWorkout/saveWeeklyGoal/requestSkipPreview are ignored while busy.
        viewModel.startPlanned(routineId, today, templateId);
        viewModel.startPlanned(routineId, today, templateId);
        viewModel.startExtraWorkout(templateId);
        viewModel.saveWeeklyGoal(4);
        viewModel.requestSkipPreview(routineId, today);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, opened.size());

        // Second start fails with ActiveSessionExistsException; must release actionBusy afterwards.
        viewModel.startExtraWorkout(templateId);
        viewModel.clearWeeklyGoal();
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, messages.size());
        assertEquals(Integer.valueOf(R.string.home_routine_active_session_conflict), messages.get(0).peek());

        // Subsequent non-session action proceeds once unlocked.
        viewModel.saveWeeklyGoal(3);
        assertEquals(1, queue.size());
        queue.remove(0).run();
    }

    @Test
    public void discardsStalePreviewResultAndErrorWhenNewerPreviewOrActionStarts() {
        List<Event<HomeViewModel.PendingPreview>> previews = new ArrayList<>();
        List<Event<Integer>> messages = new ArrayList<>();
        viewModel.previewEvent().observeForever(previews::add);
        viewModel.message().observeForever(messages::add);

        // First preview targets a missing routine (will fail); second targets the real routine.
        viewModel.requestSkipPreview("missing-routine", today);
        viewModel.requestReschedulePreview(routineId, today, 1);
        assertEquals(2, queue.size());

        // Newer succeeds first; stale failure arriving late must not emit an error message.
        queue.get(1).run();
        queue.get(0).run();
        assertEquals(1, previews.size());
        assertEquals(HomeViewModel.PreviewAction.RESCHEDULE, previews.get(0).peek().action());
        assertTrue(messages.isEmpty());

        // Starting a workout action invalidates any in-flight preview that completes later.
        queue.clear();
        viewModel.requestSkipPreview(routineId, today);
        viewModel.startExtraWorkout(templateId);
        assertEquals(2, queue.size());

        queue.get(1).run(); // completes startExtraWorkout (unlocks actionBusy & bumps previewGeneration)
        queue.get(0).run(); // late preview must be discarded
        assertEquals(1, previews.size());
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
