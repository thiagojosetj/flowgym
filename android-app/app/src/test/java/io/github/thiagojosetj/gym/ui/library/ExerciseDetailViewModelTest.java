package io.github.thiagojosetj.gym.ui.library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.ExerciseRepository;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.library.MuscleGroup;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ExerciseDetailViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private ExerciseRepository queuedRepo;
    private String customExerciseId;
    private String systemExerciseId;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();

        List<MuscleGroup> groups = LiveDataTestUtil.getOrAwaitValue(app.exercises.observeMuscleGroups());
        String muscleId = groups.get(0).group().id();

        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(app.ids);
        draft.rename("Supino Custom Teste");
        draft.setPrimaryMuscles(Collections.singletonList(muscleId));
        AtomicReference<String> customRef = new AtomicReference<>();
        app.exercises.save(draft, customRef::set, error -> {
            throw new AssertionError(error);
        });
        customExerciseId = customRef.get();

        for (ExerciseSummary summary
                : LiveDataTestUtil.getOrAwaitValue(app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if ("Supino reto com barra".equals(summary.name())) {
                systemExerciseId = summary.id();
                break;
            }
        }
        assertNotNull(systemExerciseId);

        queue = new ArrayList<>();
        AppExecutors queuedExecutors = new AppExecutors(queue::add, Runnable::run);
        queuedRepo = new ExerciseRepository(database, app.users, queuedExecutors, TestContainers.FIXED_CLOCK);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void discardsStaleReloadAndBlocksConcurrentOrPostDeleteActions() {
        ExerciseDetailViewModel vm = new ExerciseDetailViewModel(queuedRepo, customExerciseId);
        List<Event<ExerciseDetailViewModel.DeleteOutcome>> outcomes = new ArrayList<>();
        vm.deleteOutcome().observeForever(outcomes::add);

        // Initial reload is index 0; trigger reload #2 (index 1).
        vm.reload();
        assertEquals(2, queue.size());

        // Rename before reload #2 runs, then finish #2 before stale #1.
        app.exercises.loadDraft(customExerciseId, loaded -> {
            loaded.rename("Supino Custom Renomeado");
            app.exercises.save(loaded, ignored -> {
            }, error -> {
                throw new AssertionError(error);
            });
        }, error -> {
            throw new AssertionError(error);
        });

        queue.get(1).run();
        assertEquals("Supino Custom Renomeado", vm.state().getValue().detail().name());

        // Simulate stale reload #1 completing late after delete starts -> must not resurrect state.
        vm.delete();
        vm.delete();
        vm.reload();
        assertEquals(3, queue.size()); // [stale reload #1, fresh reload #2 (ran), delete #1]

        queue.get(2).run(); // delete succeeds
        assertEquals(1, outcomes.size());
        assertEquals(ExerciseDetailViewModel.DeleteOutcome.DELETED, outcomes.get(0).peek());

        // Stale reload #1 finishes after delete -> state must remain untouched / non-null? Wait:
        // stale reload #1 would load null from DB because exercise is deleted. Guard blocks overwrite.
        queue.get(0).run();
        assertNotNull(vm.state().getValue().detail());

        // Subsequent delete or reload after successful delete must be ignored (no false FAILED).
        vm.delete();
        vm.reload();
        assertEquals(3, queue.size());
        assertEquals(1, outcomes.size());
    }

    @Test
    public void releasesDeletingGuardWhenDeleteReturnsFalseForSystemExercise() {
        ExerciseDetailViewModel vm = new ExerciseDetailViewModel(queuedRepo, systemExerciseId);
        List<Event<ExerciseDetailViewModel.DeleteOutcome>> outcomes = new ArrayList<>();
        vm.deleteOutcome().observeForever(outcomes::add);

        queue.remove(0).run(); // initial load
        assertNotNull(vm.state().getValue().detail());

        vm.delete();
        vm.delete();
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, outcomes.size());
        assertEquals(ExerciseDetailViewModel.DeleteOutcome.FAILED, outcomes.get(0).peek());

        // Guard released after failure: reload works again.
        vm.reload();
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertNotNull(vm.state().getValue().detail());
    }

    @Test
    public void staleLoadCompletionBeforeDeleteDoesNotOverwriteNewerSuccess() {
        ExerciseDetailViewModel vm = new ExerciseDetailViewModel(queuedRepo, customExerciseId);
        // Constructor queued load #1 (index 0).
        app.exercises.loadDraft(customExerciseId, loaded -> {
            loaded.rename("Nome Novo");
            app.exercises.save(loaded, ignored -> {
            }, error -> {
                throw new AssertionError(error);
            });
        }, error -> {
            throw new AssertionError(error);
        });

        // Swap repository lookup effect by completing load #2 (new name) before load #1 runs;
        // verify state stays on "Nome Novo" even when load #1 resolves null after delete.
        vm.reload();
        assertEquals(2, queue.size());
        queue.get(1).run();
        assertEquals("Nome Novo", vm.state().getValue().detail().name());

        // Delete row directly underneath so stale load #1 observes null when it executes.
        app.exercises.delete(customExerciseId, ignored -> {
        }, error -> {
            throw new AssertionError(error);
        });
        queue.get(0).run();
        assertEquals("Nome Novo", vm.state().getValue().detail().name());
        assertNotNull(vm.state().getValue().detail());
    }
}
