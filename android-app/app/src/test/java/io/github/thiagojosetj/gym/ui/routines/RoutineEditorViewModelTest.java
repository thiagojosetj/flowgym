package io.github.thiagojosetj.gym.ui.routines;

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

import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class RoutineEditorViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void ignoresDoubleTapOnSaveWhileFirstSaveIsInFlightToAvoidDuplicateRoutines()
            throws Exception {
        String templateId = createTemplate();
        List<Runnable> queue = new ArrayList<>();
        RoutineRepository queuedRoutines = new RoutineRepository(
                database,
                app.users,
                app.activeSessions,
                app.routineReminders,
                new AppExecutors(queue::add, Runnable::run),
                TestContainers.FIXED_CLOCK,
                () -> ZoneOffset.UTC,
                app.ids);

        RoutineEditorViewModel vm = new RoutineEditorViewModel(
                queuedRoutines, app.templates, TestContainers.FIXED_CLOCK, ZoneOffset.UTC, null);
        List<Event<Boolean>> savedEvents = new ArrayList<>();
        vm.saved().observeForever(savedEvents::add);

        vm.setSlot(0, templateId, "Push A");
        vm.save("PPL", LocalTime.of(7, 30), 15);
        vm.save("PPL", LocalTime.of(7, 30), 15);

        assertEquals("Second save while first is in flight must be ignored", 1, queue.size());
        while (!queue.isEmpty()) {
            queue.remove(0).run();
        }

        assertEquals(1, savedEvents.size());
        assertTrue(Boolean.TRUE.equals(savedEvents.get(0).peek()));
        assertEquals(1, database.routineDao().findRoutines().size());
    }

    @Test
    public void refusesToCreateDuplicateRoutineWhenEditingRoutineThatFailedToLoad()
            throws Exception {
        String templateId = createTemplate();
        RoutineEditorViewModel vm = new RoutineEditorViewModel(
                app.routines, app.templates, TestContainers.FIXED_CLOCK, ZoneOffset.UTC,
                "missing-routine-id");
        List<Event<Integer>> errorEvents = new ArrayList<>();
        List<Event<Boolean>> savedEvents = new ArrayList<>();
        vm.error().observeForever(errorEvents::add);
        vm.saved().observeForever(savedEvents::add);

        vm.setSlot(0, templateId, "Push A");
        vm.save("Acidental", LocalTime.of(7, 30), 15);

        assertTrue("Saving after failed load must emit an error instead of creating a new routine",
                !errorEvents.isEmpty());
        assertTrue(savedEvents.isEmpty());
        assertTrue(database.routineDao().findRoutines().isEmpty());
    }

    private String createTemplate() throws Exception {
        List<ExerciseSummary> library = LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()));
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(library.get(0).id()), refs::set,
                err -> { throw new AssertionError(err); });
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Push A");
        draft.addExercises(refs.get(), new TemplateDefaults(2, RepRange.exactly(10), 40, 60));
        AtomicReference<String> templateId = new AtomicReference<>();
        app.templates.save(draft, templateId::set, err -> { throw new AssertionError(err); });
        assertNotNull(templateId.get());
        return templateId.get();
    }
}
