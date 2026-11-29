package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.Equipment;
import io.github.thiagojosetj.gym.domain.library.ExerciseDetail;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.library.MuscleGroup;
import io.github.thiagojosetj.gym.domain.library.MuscleNode;
import io.github.thiagojosetj.gym.domain.library.MuscleRoleScope;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.ExerciseProgress;
import io.github.thiagojosetj.gym.domain.progress.MuscleWorkload;
import io.github.thiagojosetj.gym.domain.progress.ProgressSnapshot;
import io.github.thiagojosetj.gym.domain.progress.TrainingPeriod;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.SessionHistoryEntry;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class ExerciseRepositoryTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer container;
    private MutableClock clock;
    private ExerciseRepository repository;
    private List<MuscleGroup> groups;
    private List<Equipment> equipment;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        clock = MutableClock.at("2026-09-21T12:00:00Z");
        container = TestContainers.create(context, database, clock);
        container.start(); // creates the local user and seeds the catalog (synchronously here)
        repository = container.exercises;
        groups = LiveDataTestUtil.getOrAwaitValue(repository.observeMuscleGroups());
        equipment = LiveDataTestUtil.getOrAwaitValue(repository.observeEquipment());
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void hierarchyHasGroupsWithSubgroups() {
        MuscleGroup back = group("back");
        List<String> codes = new ArrayList<>();
        for (MuscleNode node : back.subgroups()) {
            codes.add(node.code());
        }
        assertTrue(codes.containsAll(Arrays.asList(
                "back.lats", "back.upper_traps", "back.mid_lower_traps", "back.rhomboids")));
        assertEquals("Peito", groups.get(0).group().name());
    }

    @Test
    public void searchIgnoresCaseAccentsAndMatchesPartOfTheName() throws Exception {
        assertContains(library(ExerciseFilter.none().withQuery("ELEVAÇÃO")), "Elevação lateral com halteres");
        assertContains(library(ExerciseFilter.none().withQuery("elevacao")), "Elevação lateral com halteres");
        assertContains(library(ExerciseFilter.none().withQuery("pino ret")), "Supino reto com barra");
    }

    @Test
    public void searchMatchesGymAliases() throws Exception {
        assertContains(library(ExerciseFilter.none().withQuery("puxador")), "Puxada frontal na polia");
        assertContains(library(ExerciseFilter.none().withQuery("stiff")), "Levantamento terra romeno (stiff)");
    }

    @Test
    public void punctuationInQueriesNeverActsAsWildcard() throws Exception {
        // "%" and "_" are removed by normalization; SqlLike.escape is a second line of defence.
        assertEquals(library(ExerciseFilter.none()).size(), library(ExerciseFilter.none().withQuery("%")).size());
        assertEquals(0, library(ExerciseFilter.none().withQuery("zzzz")).size());
    }

    @Test
    public void groupFilterIncludesExercisesLinkedToItsSubgroups() throws Exception {
        List<ExerciseSummary> back = library(ExerciseFilter.none().withMuscleGroup(group("back").group().id()));
        assertContains(back, "Puxada frontal na polia");   // linked to back.lats
        assertContains(back, "Encolhimento com barra");    // linked to back.upper_traps
        for (ExerciseSummary s : back) {
            assertEquals("Costas", s.primaryGroupName());
        }
    }

    @Test
    public void subgroupFilterNarrowsTheGroup() throws Exception {
        MuscleGroup back = group("back");
        String traps = subgroup(back, "back.upper_traps").id();
        List<ExerciseSummary> result = library(ExerciseFilter.none()
                .withMuscleGroup(back.group().id()).withMuscleSubgroup(traps));
        assertContains(result, "Encolhimento com barra");
        assertFalse(names(result).contains("Puxada frontal na polia"));
    }

    @Test
    public void roleScopeSelectsPrimaryOrSecondaryLinks() throws Exception {
        String triceps = group("triceps").group().id();
        List<ExerciseSummary> primary = library(ExerciseFilter.none().withMuscleGroup(triceps));
        List<ExerciseSummary> secondary = library(ExerciseFilter.none().withMuscleGroup(triceps)
                .withRoleScope(MuscleRoleScope.SECONDARY));
        List<ExerciseSummary> any = library(ExerciseFilter.none().withMuscleGroup(triceps)
                .withRoleScope(MuscleRoleScope.ANY));

        assertContains(primary, "Tríceps na polia");
        assertFalse(names(primary).contains("Supino reto com barra"));
        assertContains(secondary, "Supino reto com barra");
        // "Any" is the UNION: an exercise can hit one triceps head as primary and another as
        // secondary (e.g. skull crusher), so it appears in both lists but only once here.
        HashSet<String> union = new HashSet<>(names(primary));
        union.addAll(names(secondary));
        assertEquals(union, new HashSet<>(names(any)));
        assertContains(primary, "Tríceps testa com barra W");
        assertContains(secondary, "Tríceps testa com barra W");
    }

    @Test
    public void filtersCombineWithAnd() throws Exception {
        MuscleGroup back = group("back");
        String lats = subgroup(back, "back.lats").id();
        String cable = equipmentId("cable");
        List<ExerciseSummary> result = library(ExerciseFilter.none()
                .withMuscleGroup(back.group().id()).withMuscleSubgroup(lats)
                .withEquipment(Collections.singleton(cable)));

        assertContains(result, "Puxada frontal na polia");
        assertFalse(names(result).contains("Barra fixa (pegada pronada)")); // lats, but not cable
        assertFalse(names(result).contains("Face pull na polia"));          // cable, but not lats
    }

    @Test
    public void equipmentFilterMatchesAnyOfTheSelected() throws Exception {
        List<ExerciseSummary> result = library(ExerciseFilter.none()
                .withEquipment(new HashSet<>(Arrays.asList(equipmentId("pull_up_bar"), equipmentId("dip_station")))));
        assertContains(result, "Barra fixa supinada");
        assertContains(result, "Mergulho nas paralelas");
    }

    @Test
    public void customExercisesOfOtherUsersAreHidden() throws Exception {
        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO exercise (id, owner_user_id, name, search_text, tracking_type, load_basis,"
                        + " implement_count, laterality, is_active, created_at, updated_at, sync_status)"
                        + " VALUES ('foreign-ex', 'someone-else', 'Exercício de outra pessoa',"
                        + " 'exercicio de outra pessoa', 'WEIGHT_REPS', 'TOTAL', 1, 'BILATERAL', 1, 0, 0, 'PENDING')");

        assertEquals(0, library(ExerciseFilter.none().withQuery("outra pessoa")).size());
    }

    @Test
    public void detailSeparatesPrimaryAndSecondaryMuscles() {
        String benchId = idOf("Supino reto com barra");
        AtomicReference<ExerciseDetail> detail = new AtomicReference<>();
        repository.loadDetail(benchId, detail::set, e -> { throw new AssertionError(e); });

        ExerciseDetail d = detail.get();
        assertNotNull(d);
        assertEquals("Peito · Peitoral médio (porção esternal)", d.primaryMuscles().get(0).qualifiedName());
        assertEquals(2, d.secondaryMuscles().size());
        assertEquals(Arrays.asList("Barra", "Banco"), d.equipmentNames());
        assertEquals(4, d.instructionSteps().size());
        assertFalse(d.custom());
    }

    @Test
    public void detailOfUnknownExerciseIsNull() {
        AtomicReference<ExerciseDetail> detail = new AtomicReference<>(null);
        boolean[] called = {false};
        repository.loadDetail("missing", d -> { detail.set(d); called[0] = true; }, e -> { throw new AssertionError(e); });
        assertTrue(called[0]);
        assertNull(detail.get());
    }

    @Test
    public void refsKeepTheRequestedOrderAndSkipUnknownIds() {
        String bench = idOf("Supino reto com barra");
        String row = idOf("Remada unilateral com halter (serrote)");
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        repository.loadRefs(Arrays.asList(row, "missing", bench), refs::set, e -> { throw new AssertionError(e); });

        assertEquals(2, refs.get().size());
        assertEquals(row, refs.get().get(0).id());
        assertTrue(refs.get().get(0).isUnilateral());
        assertTrue(refs.get().get(0).isLoadPerImplement());
        assertEquals(bench, refs.get().get(1).id());
    }

    @Test
    public void everyExerciseHasExactlyOneHighlightedPrimaryMuscle() {
        // sort_order 0 must be a PRIMARY link for every catalog exercise.
        for (ExerciseMuscleEntity link : allLinksWithSortZero()) {
            assertEquals(MuscleRole.PRIMARY, link.role);
        }
    }

    @Test
    public void customExerciseCanBeCreatedSearchedFilteredAndReadInDetail() throws Exception {
        String upperChest = subgroup(group("chest"), "chest.upper").id();
        String triceps = group("triceps").group().id();
        String dumbbell = equipmentId("dumbbell");

        CustomExerciseDraft first = CustomExerciseDraft.newExercise(container.ids);
        first.rename("Supino no chão com halteres");
        first.setAliases("Floor press, Supino chao");
        first.setDescription("Amplitude reduzida pelo chão.");
        first.setInstructions("Deite no chão\nEmpurre os halteres");
        first.setTips("Controle a descida.");
        first.setCommonMistakes("Bater os cotovelos no chão.");
        first.setNotes("Bom para tríceps.");
        first.setTrackingType(TrackingType.WEIGHT_REPS);
        first.setLoadBasis(LoadBasis.PER_IMPLEMENT);
        first.setImplementCount(2);
        first.setLaterality(Laterality.BILATERAL);
        first.setPrimaryMuscles(Collections.singletonList(upperChest));
        first.setSecondaryMuscles(Collections.singletonList(triceps));
        first.setEquipment(Collections.singletonList(dumbbell));
        String firstId = saveCustom(first);

        // Multiple custom exercises share null code without hitting the unique(code) index.
        CustomExerciseDraft second = CustomExerciseDraft.newExercise(container.ids);
        second.rename("Prancha lateral");
        second.setTrackingType(TrackingType.DURATION);
        second.setPrimaryMuscles(Collections.singletonList(group("abs").group().id()));
        String secondId = saveCustom(second);

        List<ExerciseSummary> byAlias = library(ExerciseFilter.none().withQuery("FLOOR PRESS"));
        assertEquals(1, byAlias.size());
        assertEquals(firstId, byAlias.get(0).id());
        assertTrue(byAlias.get(0).custom());

        List<ExerciseSummary> filtered = library(ExerciseFilter.none()
                .withMuscleGroup(group("triceps").group().id())
                .withRoleScope(MuscleRoleScope.SECONDARY)
                .withEquipment(Collections.singleton(dumbbell)));
        assertContains(filtered, "Supino no chão com halteres");

        List<ExerciseSummary> secondFound = library(ExerciseFilter.none().withQuery("Prancha lateral"));
        assertEquals(1, secondFound.size());
        assertEquals(secondId, secondFound.get(0).id());
        assertTrue(secondFound.get(0).custom());

        ExerciseDetail detail = loadDetail(firstId);
        assertNotNull(detail);
        assertTrue(detail.custom());
        assertEquals("Supino no chão com halteres", detail.name());
        assertEquals(LoadBasis.PER_IMPLEMENT, detail.loadBasis());
        assertEquals(2, detail.implementCount());
        assertEquals(Arrays.asList("Deite no chão", "Empurre os halteres"), detail.instructionSteps());
        assertEquals(1, detail.primaryMuscles().size());
        assertEquals(1, detail.secondaryMuscles().size());
        assertEquals(Collections.singletonList("Halteres"), detail.equipmentNames());
    }

    @Test
    public void editingCustomExerciseUpdatesFieldsMusclesAndSyncStatusPreservingCreationTime()
            throws Exception {
        String chest = subgroup(group("chest"), "chest.middle").id();
        String back = subgroup(group("back"), "back.lats").id();
        String barbell = equipmentId("barbell");
        String cable = equipmentId("cable");

        CustomExerciseDraft created = CustomExerciseDraft.newExercise(container.ids);
        created.rename("Exercício inicial");
        created.setPrimaryMuscles(Collections.singletonList(chest));
        created.setEquipment(Collections.singletonList(barbell));
        String id = saveCustom(created);
        long createdAt = scalarLong("SELECT created_at FROM exercise WHERE id = '" + id + "'");

        clock.advance(Duration.ofMinutes(5));
        AtomicReference<CustomExerciseDraft> loadedRef = new AtomicReference<>();
        repository.loadDraft(id, loadedRef::set, e -> { throw new AssertionError(e); });
        CustomExerciseDraft edited = loadedRef.get();
        edited.rename("Exercício renomeado");
        edited.setAliases("Apelido novo");
        edited.setPrimaryMuscles(Collections.singletonList(back));
        edited.setEquipment(Collections.singletonList(cable));
        saveCustom(edited);

        assertEquals(createdAt, scalarLong("SELECT created_at FROM exercise WHERE id = '" + id + "'"));
        assertEquals(clock.millis(), scalarLong("SELECT updated_at FROM exercise WHERE id = '" + id + "'"));
        assertEquals("PENDING", scalarString("SELECT sync_status FROM exercise WHERE id = '" + id + "'"));
        assertEquals(1, library(ExerciseFilter.none().withQuery("apelido novo")).size());

        ExerciseDetail detail = loadDetail(id);
        assertEquals("Costas · Latíssimo do dorso", detail.primaryMuscles().get(0).qualifiedName());
        assertEquals(Collections.singletonList("Polia (cabo)"), detail.equipmentNames());
    }

    @Test
    public void systemAndForeignExercisesCannotBeLoadedEditedOrDeleted() {
        String systemId = idOf("Supino reto com barra");
        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO exercise (id, owner_user_id, name, search_text, tracking_type, load_basis,"
                        + " implement_count, laterality, is_active, created_at, updated_at, sync_status)"
                        + " VALUES ('foreign-ex', 'someone-else', 'Exercício alheio',"
                        + " 'exercicio alheio', 'WEIGHT_REPS', 'TOTAL', 1, 'BILATERAL', 1, 0, 0, 'SYNCED')");

        for (String protectedId : Arrays.asList(systemId, "foreign-ex")) {
            AtomicReference<Throwable> loadErr = new AtomicReference<>();
            repository.loadDraft(protectedId, d -> { throw new AssertionError("Should refuse " + protectedId); },
                    loadErr::set);
            assertTrue(loadErr.get() instanceof ExerciseRepository.ExerciseNotFoundException);

            CustomExerciseDraft forged = CustomExerciseDraft.existing(
                    protectedId, "Alterado", null, null, null, null, null, null,
                    TrackingType.WEIGHT_REPS, LoadBasis.TOTAL, 1, Laterality.BILATERAL,
                    Collections.singletonList(group("chest").group().id()),
                    Collections.emptyList(), Collections.emptyList());
            AtomicReference<Throwable> saveErr = new AtomicReference<>();
            repository.save(forged, id -> { throw new AssertionError("Should refuse " + protectedId); },
                    saveErr::set);
            assertTrue(saveErr.get() instanceof ExerciseRepository.ExerciseNotFoundException);

            AtomicBoolean deleted = new AtomicBoolean(true);
            repository.delete(protectedId, deleted::set, e -> { throw new AssertionError(e); });
            assertFalse(deleted.get());
        }

        assertEquals(1, scalarLong("SELECT is_active FROM exercise WHERE id = '" + systemId + "'"));
        assertEquals(1, scalarLong("SELECT is_active FROM exercise WHERE id = 'foreign-ex'"));
    }

    @Test
    public void deletingCustomExerciseIsLogicalIdempotentAndPreservesHistoryStatsAndTemplates()
            throws Exception {
        String chestId = group("chest").group().id();
        String middleChest = subgroup(group("chest"), "chest.middle").id();
        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(container.ids);
        draft.rename("Supino guilhotina personalizado");
        draft.setPrimaryMuscles(Collections.singletonList(middleChest));
        String customId = saveCustom(draft);

        // Add the custom exercise to a template, then train and finish a session with it.
        AtomicReference<List<ExerciseRef>> refsRef = new AtomicReference<>();
        repository.loadRefs(Collections.singletonList(customId), refsRef::set,
                e -> { throw new AssertionError(e); });
        TemplateDraft tpl = TemplateDraft.newTemplate(container.ids);
        tpl.rename("Peito custom");
        tpl.addExercises(refsRef.get(), TemplateDefaults.standard());
        AtomicReference<String> templateIdRef = new AtomicReference<>();
        container.templates.save(tpl, templateIdRef::set, e -> { throw new AssertionError(e); });
        String templateId = templateIdRef.get();

        AtomicReference<String> sessionIdRef = new AtomicReference<>();
        container.activeSessions.startFromTemplate(templateId, sessionIdRef::set,
                e -> { throw new AssertionError(e); });
        String sessionId = sessionIdRef.get();
        AtomicReference<ActiveSession> sessionRef = new AtomicReference<>();
        container.activeSessions.loadSession(sessionId, sessionRef::set,
                e -> { throw new AssertionError(e); });
        String firstSetId = sessionRef.get().exercises().get(0).sets().get(0).id();
        container.activeSessions.confirmSet(sessionId, firstSetId,
                new SetValues(Weight.of(50, WeightUnit.KILOGRAM), 10, null, null, null),
                () -> {}, e -> { throw new AssertionError(e); });
        container.activeSessions.finish(sessionId, summary -> {},
                e -> { throw new AssertionError(e); });

        // Delete the custom exercise at t + 10 min, then delete again at t + 20 min.
        clock.advance(Duration.ofMinutes(10));
        long deletedAt = clock.millis();
        AtomicBoolean firstDelete = new AtomicBoolean(false);
        repository.delete(customId, firstDelete::set, e -> { throw new AssertionError(e); });
        assertTrue(firstDelete.get());

        clock.advance(Duration.ofMinutes(10));
        AtomicBoolean secondDelete = new AtomicBoolean(true);
        repository.delete(customId, secondDelete::set, e -> { throw new AssertionError(e); });
        assertFalse(secondDelete.get());
        // Deleting a second time must not move the tombstone timestamp.
        assertEquals(deletedAt, scalarLong("SELECT deleted_at FROM exercise WHERE id = '" + customId + "'"));
        assertEquals(0, scalarLong("SELECT is_active FROM exercise WHERE id = '" + customId + "'"));
        assertEquals("PENDING", scalarString("SELECT sync_status FROM exercise WHERE id = '" + customId + "'"));

        // Gone from the library and from detail lookup.
        assertEquals(0, library(ExerciseFilter.none().withQuery("guilhotina")).size());
        assertNull(loadDetail(customId));

        // History, per-exercise progress (falls back to snapshot name), muscle stats, and template remain intact.
        List<SessionHistoryEntry> history = LiveDataTestUtil.getOrAwaitValue(container.history.observeHistory());
        assertEquals(1, history.size());
        assertEquals(1, history.get(0).performedSets());

        AtomicReference<ExerciseProgress> progressRef = new AtomicReference<>();
        container.progress.loadExercise(customId, progressRef::set, e -> { throw new AssertionError(e); });
        assertEquals("Supino guilhotina personalizado", progressRef.get().name());
        assertEquals(1, progressRef.get().sessions().size());
        assertEquals(500_000L, progressRef.get().sessions().get(0).volumeGrams());

        LocalDate today = LocalDate.of(2026, 9, 21);
        ProgressSnapshot snapshot = LiveDataTestUtil.getOrAwaitValue(
                container.progress.observePeriod(TrainingPeriod.weekOf(today, DayOfWeek.MONDAY)));
        assertEquals(1, snapshot.statistics().muscles().size());
        MuscleWorkload workload = snapshot.statistics().muscles().get(0);
        assertEquals(chestId, workload.muscleGroupId());
        assertEquals(1, workload.primarySets());

        AtomicReference<TemplateDraft> loadedTpl = new AtomicReference<>();
        container.templates.loadDraft(templateId, loadedTpl::set, e -> { throw new AssertionError(e); });
        assertEquals(1, loadedTpl.get().exercises().size());
        assertEquals("Supino guilhotina personalizado",
                loadedTpl.get().exercises().get(0).exercise().name());
    }

    // ------------------------------------------------------------------ helpers

    private List<ExerciseSummary> library(ExerciseFilter filter) throws Exception {
        return LiveDataTestUtil.getOrAwaitValue(repository.observeLibrary(filter));
    }

    private MuscleGroup group(String code) {
        for (MuscleGroup g : groups) {
            if (g.group().code().equals(code)) {
                return g;
            }
        }
        throw new AssertionError("No group " + code);
    }

    private static MuscleNode subgroup(MuscleGroup group, String code) {
        for (MuscleNode n : group.subgroups()) {
            if (n.code().equals(code)) {
                return n;
            }
        }
        throw new AssertionError("No subgroup " + code);
    }

    private String equipmentId(String code) {
        for (Equipment e : equipment) {
            if (e.code().equals(code)) {
                return e.id();
            }
        }
        throw new AssertionError("No equipment " + code);
    }

    private String idOf(String name) {
        try {
            for (ExerciseSummary s : library(ExerciseFilter.none())) {
                if (s.name().equals(name)) {
                    return s.id();
                }
            }
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("No exercise " + name);
    }

    private List<ExerciseMuscleEntity> allLinksWithSortZero() {
        List<ExerciseMuscleEntity> result = new ArrayList<>();
        try (android.database.Cursor c = database.getOpenHelper().getReadableDatabase()
                .query("SELECT exercise_id, muscle_id, role FROM exercise_muscle WHERE sort_order = 0")) {
            while (c.moveToNext()) {
                result.add(new ExerciseMuscleEntity(c.getString(0), c.getString(1),
                        MuscleRole.valueOf(c.getString(2)), 0));
            }
        }
        assertFalse(result.isEmpty());
        return result;
    }

    private static List<String> names(List<ExerciseSummary> list) {
        List<String> names = new ArrayList<>();
        for (ExerciseSummary s : list) {
            names.add(s.name());
        }
        return names;
    }

    private static void assertContains(List<ExerciseSummary> list, String name) {
        assertTrue("Expected '" + name + "' in " + names(list), names(list).contains(name));
    }

    private String saveCustom(CustomExerciseDraft draft) {
        AtomicReference<String> id = new AtomicReference<>();
        repository.save(draft, id::set, e -> { throw new AssertionError(e); });
        return id.get();
    }

    private ExerciseDetail loadDetail(String exerciseId) {
        AtomicReference<ExerciseDetail> ref = new AtomicReference<>();
        repository.loadDetail(exerciseId, ref::set, e -> { throw new AssertionError(e); });
        return ref.get();
    }

    private long scalarLong(String sql) {
        try (Cursor c = database.getOpenHelper().getReadableDatabase().query(sql)) {
            assertTrue(c.moveToFirst());
            return c.getLong(0);
        }
    }

    private String scalarString(String sql) {
        try (Cursor c = database.getOpenHelper().getReadableDatabase().query(sql)) {
            assertTrue(c.moveToFirst());
            return c.getString(0);
        }
    }
}
