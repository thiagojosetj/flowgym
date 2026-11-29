package io.github.thiagojosetj.gym.ui.library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.ExerciseDetail;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.library.MuscleGroup;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class ExerciseEditorViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private String chestId;
    private String backId;

    @Before
    public void setUp() throws Exception {
        database = TestContainers.inMemoryDatabase();
        app = TestContainers.create(database);
        app.start();
        List<MuscleGroup> groups = LiveDataTestUtil.getOrAwaitValue(app.exercises.observeMuscleGroups());
        chestId = groups.get(0).subgroups().get(0).id();
        backId = groups.get(1).subgroups().get(0).id();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void newDraftStartsReadyWithDefaultsAndBlocksInvalidSave() throws Exception {
        ExerciseEditorViewModel vm = new ExerciseEditorViewModel(app.exercises, app.ids, null);
        ExerciseEditorState initial = state(vm);
        assertTrue(initial.isNew());
        assertTrue(initial.editable());
        assertEquals(TrackingType.WEIGHT_REPS, initial.trackingType());
        assertEquals(LoadBasis.TOTAL, initial.loadBasis());
        assertEquals(Laterality.BILATERAL, initial.laterality());
        assertFalse(vm.hasUnsavedChanges());
        assertTrue(initial.errors().isEmpty());

        // Saving with blank name and no primary muscle publishes errors and does not save.
        vm.save();
        ExerciseEditorState afterInvalid = state(vm);
        assertTrue(afterInvalid.errors().contains(CustomExerciseDraft.Error.NAME_BLANK));
        assertTrue(afterInvalid.errors().contains(CustomExerciseDraft.Error.NO_PRIMARY_MUSCLE));
        assertTrue(vm.events().getValue() == null);

        // Fixing both clears the visible errors and allows saving.
        vm.rename("Crucifixo invertido personalizado");
        vm.setPrimaryMuscles(Collections.singletonList(backId));
        assertTrue(vm.hasUnsavedChanges());
        assertTrue(state(vm).errors().isEmpty());

        vm.save();
        Event<ExerciseEditorViewModel.EditorEvent> event = vm.events().getValue();
        assertNotNull(event);
        assertEquals(ExerciseEditorViewModel.EditorEvent.SAVED, event.consume());
        assertFalse(vm.hasUnsavedChanges());
    }

    @Test
    public void editingExistingCustomExerciseLoadsAndPersistsChanges() throws Exception {
        CustomExerciseDraft seed = CustomExerciseDraft.newExercise(app.ids);
        seed.rename("Remada cavalinho");
        seed.setPrimaryMuscles(Collections.singletonList(backId));
        AtomicReference<String> idRef = new AtomicReference<>();
        app.exercises.save(seed, idRef::set, e -> { throw new AssertionError(e); });
        String id = idRef.get();

        ExerciseEditorViewModel vm = new ExerciseEditorViewModel(app.exercises, app.ids, id);
        ExerciseEditorState loaded = state(vm);
        assertFalse(loaded.isNew());
        assertTrue(loaded.editable());
        assertEquals("Remada cavalinho", loaded.name());
        assertFalse(vm.hasUnsavedChanges());

        vm.rename("Remada cavalinho fechada");
        vm.setPrimaryMuscles(Collections.singletonList(chestId));
        assertTrue(vm.hasUnsavedChanges());
        vm.save();

        assertEquals(ExerciseEditorViewModel.EditorEvent.SAVED, vm.events().getValue().consume());
        AtomicReference<ExerciseDetail> detail = new AtomicReference<>();
        app.exercises.loadDetail(id, detail::set, e -> { throw new AssertionError(e); });
        assertEquals("Remada cavalinho fechada", detail.get().name());
        assertEquals(chestId, detail.get().primaryMuscles().get(0).muscleId());
    }

    @Test
    public void loadingASystemExerciseFailsCleanly() throws Exception {
        List<ExerciseSummary> catalog = LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()));
        String systemId = catalog.get(0).id();

        ExerciseEditorViewModel vm = new ExerciseEditorViewModel(app.exercises, app.ids, systemId);
        ExerciseEditorState loaded = state(vm);
        assertEquals(ExerciseEditorState.Status.LOAD_FAILED, loaded.status());
        assertFalse(loaded.editable());
    }

    private static ExerciseEditorState state(ExerciseEditorViewModel vm) throws Exception {
        return LiveDataTestUtil.getOrAwaitValue(vm.state());
    }
}
