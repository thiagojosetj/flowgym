package io.github.thiagojosetj.gym.ui.routines;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
public class RoutineListViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private RoutineListViewModel viewModel;
    private String routineId;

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
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, error -> {
            throw new AssertionError(error);
        });
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Treino Rotina");
        draft.addExercises(refs.get(), new TemplateDefaults(2, RepRange.exactly(10), 40, 60));
        AtomicReference<String> tplRef = new AtomicReference<>();
        app.templates.save(draft, tplRef::set, error -> {
            throw new AssertionError(error);
        });

        LocalDate today = TestContainers.FIXED_CLOCK.instant().atZone(ZoneOffset.UTC).toLocalDate();
        List<RoutineSlot> slots = List.of(
                RoutineSlot.workout(0, tplRef.get(), null),
                RoutineSlot.rest(1, null),
                RoutineSlot.rest(2, null));
        AtomicReference<String> ref = new AtomicReference<>();
        app.routines.saveRoutine(null, "Ciclo Base", RoutineKind.CYCLE, today, slots,
                new RoutineReminderConfig(false, LocalTime.of(8, 0), 0),
                false, ref::set, error -> {
                    throw new AssertionError(error);
                });
        routineId = ref.get();

        queue = new ArrayList<>();
        AppExecutors queuedExecutors = new AppExecutors(queue::add, Runnable::run);
        RoutineReminderScheduler queuedReminders = new RoutineReminderScheduler(
                database, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC,
                queuedExecutors, RoutineReminderScheduler.noOpGateway());
        RoutineRepository queuedRoutines = new RoutineRepository(
                database, app.users, app.activeSessions, queuedReminders,
                queuedExecutors, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC, app.ids);
        viewModel = new RoutineListViewModel(queuedRoutines);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void ignoresConcurrentRoutineActionsAndReleasesAfterSuccessOrFailure() throws Exception {
        List<Event<Integer>> messages = new ArrayList<>();
        viewModel.message().observeForever(messages::add);

        // Double-tap setActive and concurrent delete must be ignored while the first runs.
        viewModel.setActive(routineId, true);
        viewModel.setActive(routineId, false);
        viewModel.delete(routineId);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertTrue(messages.isEmpty());
        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.routines.observeRoutines()).get(0).active());

        // A failing setActive releases actionBusy and surfaces the error message.
        viewModel.setActive("missing-routine", true);
        viewModel.setActive(routineId, false);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, messages.size());
        assertEquals(Integer.valueOf(R.string.routine_error_action_failed), messages.get(0).peek());

        // Subsequent deactivate and delete proceed once unlocked.
        viewModel.setActive(routineId, false);
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertFalse(LiveDataTestUtil.getOrAwaitValue(app.routines.observeRoutines()).get(0).active());

        viewModel.delete(routineId);
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.routines.observeRoutines()).isEmpty());
    }
}
