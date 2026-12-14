package io.github.thiagojosetj.gym.data.seed;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.MuscleEntity;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.Equipment;
import io.github.thiagojosetj.gym.domain.library.ExerciseDetail;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.library.MuscleGroup;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class CatalogSeederTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private CatalogSeeder seeder;
    private String json;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase();
        seeder = new CatalogSeeder(database, () -> context.getAssets().open(CatalogSeeder.ASSET_PATH),
                TestContainers.FIXED_CLOCK);
        try (InputStream in = context.getAssets().open(CatalogSeeder.ASSET_PATH)) {
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void retiringAnExerciseDeactivatesItButKeepsItsMusclesAndEquipment() throws Exception {
        // Regression (review 2026-09-22): a re-seed used to delete the links of every system
        // exercise, including the ones it had just retired, so old templates lost their muscles.
        seeder.seedIfNeeded();
        JSONObject catalog = new JSONObject(json);
        JSONArray exercises = catalog.getJSONArray("exercises");
        String retiredId = exercises.getJSONObject(0).getString("id");
        exercises.remove(0);
        byte[] nextCatalog = catalog.toString().getBytes(StandardCharsets.UTF_8);
        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CATALOG_VERSION, "0"));

        CatalogSeeder next = new CatalogSeeder(database, () -> new ByteArrayInputStream(nextCatalog),
                TestContainers.FIXED_CLOCK);
        assertTrue(next.seedIfNeeded());

        assertEquals(0, count("SELECT is_active FROM exercise WHERE id = '" + retiredId + "'"));
        assertTrue(count("SELECT COUNT(*) FROM exercise_muscle WHERE exercise_id = '" + retiredId + "'") > 0);
        assertTrue(count("SELECT COUNT(*) FROM exercise_equipment WHERE exercise_id = '" + retiredId + "'") > 0);
        // Exercises still in the catalog keep exactly one highlighted primary muscle.
        assertEquals(0, count("SELECT COUNT(*) FROM exercise e WHERE e.owner_user_id IS NULL AND e.is_active = 1"
                + " AND NOT EXISTS (SELECT 1 FROM exercise_muscle em WHERE em.exercise_id = e.id"
                + " AND em.role = 'PRIMARY' AND em.sort_order = 0)"));
    }

    private int count(String sql) {
        try (Cursor c = database.getOpenHelper().getReadableDatabase().query(sql)) {
            assertTrue(c.moveToFirst());
            return c.getInt(0);
        }
    }

    @Test
    public void seedsTheTrainingTechniquesWithTheirExplanations() throws Exception {
        assertTrue(seeder.seedIfNeeded());

        assertEquals(12, count("SELECT COUNT(*) FROM training_technique WHERE is_active = 1"));
        // Warm-up must not count as a working set: it stays out of volume and records.
        assertEquals(0, count("SELECT counts_as_working_set FROM training_technique WHERE code = 'AQ'"));
        assertEquals(1, count("SELECT counts_as_working_set FROM training_technique WHERE code = 'D'"));
        assertEquals(6, count("SELECT COUNT(*) FROM training_technique WHERE scope = 'SET'"));
        assertEquals(2, count("SELECT COUNT(*) FROM training_technique WHERE scope = 'EXERCISE'"));
        assertEquals(4, count("SELECT COUNT(*) FROM training_technique WHERE scope = 'GROUP'"));
        // Every technique explains itself (the ⓘ has something to show).
        assertEquals(0, count("SELECT COUNT(*) FROM training_technique"
                + " WHERE description IS NULL OR instructions IS NULL"));
        assertEquals(0, count("SELECT COUNT(*) FROM training_technique WHERE owner_user_id IS NOT NULL"));
    }

    @Test
    public void bundledVersionConstantMatchesTheJson() throws Exception {
        assertEquals(CatalogSeeder.BUNDLED_VERSION, CatalogSeeder.parse(json, 0).version);
    }

    @Test
    public void catalogIsConsistent() throws Exception {
        CatalogSeeder.Parsed parsed = CatalogSeeder.parse(json, 0);

        Set<String> ids = new HashSet<>();
        for (MuscleEntity m : parsed.muscles) {
            assertTrue("duplicate id " + m.id, ids.add(m.id));
        }
        for (ExerciseEntity e : parsed.exercises) {
            assertTrue("duplicate id " + e.id, ids.add(e.id));
            assertFalse("blank search text for " + e.code, e.searchText.isEmpty());
            assertTrue("instructions for " + e.code, e.instructions != null && !e.instructions.isEmpty());
        }
        Set<String> withPrimary = new HashSet<>();
        for (ExerciseMuscleEntity link : parsed.exerciseMuscles) {
            if (link.role == MuscleRole.PRIMARY) {
                withPrimary.add(link.exerciseId);
            }
        }
        assertEquals("every exercise needs a primary muscle", parsed.exercises.size(), withPrimary.size());
        // The product asks for at least these 12 groups; we also ship "Adutores".
        long groups = parsed.muscles.stream().filter(m -> m.parentId == null).count();
        assertTrue(groups >= 12);
    }

    @Test
    public void searchTextIsNormalizedAndIncludesAliases() throws Exception {
        CatalogSeeder.Parsed parsed = CatalogSeeder.parse(json, 0);
        ExerciseEntity lateral = parsed.exercises.stream()
                .filter(e -> "lateral_raise".equals(e.code)).findFirst().orElseThrow();
        assertTrue(lateral.searchText.startsWith("elevacao lateral com halteres"));
        assertTrue(lateral.searchText.contains("lateral raise"));
    }

    @Test
    public void seedsOnceAndIsIdempotent() throws Exception {
        assertTrue(seeder.seedIfNeeded());
        int count = database.catalogDao().countActiveSystemExercises();
        assertTrue(count > 0);
        assertEquals(Integer.toString(CatalogSeeder.BUNDLED_VERSION),
                database.metadataDao().get(AppMetadataEntity.KEY_CATALOG_VERSION));

        assertFalse(seeder.seedIfNeeded());
        assertEquals(count, database.catalogDao().countActiveSystemExercises());
    }

    @Test
    public void reseedingAnOlderVersionUpdatesInPlaceWithoutDuplicates() throws Exception {
        seeder.seedIfNeeded();
        int count = database.catalogDao().countActiveSystemExercises();

        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CATALOG_VERSION, "0"));
        assertTrue(seeder.seedIfNeeded());

        assertEquals(count, database.catalogDao().countActiveSystemExercises());
    }

    @Test
    public void reseedingKeepsUserExercisesActiveVisibleAndWithTheirMusclesAndEquipment() throws Exception {
        AppContainer app = TestContainers.create(database);
        app.start();

        List<MuscleGroup> groups = LiveDataTestUtil.getOrAwaitValue(app.exercises.observeMuscleGroups());
        List<Equipment> equipment = LiveDataTestUtil.getOrAwaitValue(app.exercises.observeEquipment());
        String primaryMuscleId = groups.get(0).subgroups().get(0).id();
        String secondaryMuscleId = groups.get(1).group().id();
        String equipmentId = equipment.get(0).id();

        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(app.ids);
        draft.rename("Supino personalizado");
        draft.setPrimaryMuscles(Collections.singletonList(primaryMuscleId));
        draft.setSecondaryMuscles(Collections.singletonList(secondaryMuscleId));
        draft.setEquipment(Collections.singletonList(equipmentId));
        AtomicReference<String> savedId = new AtomicReference<>();
        app.exercises.save(draft, savedId::set, e -> { throw new AssertionError(e); });
        String customId = savedId.get();

        // Simulate a newer catalog arriving on app update (stored version < BUNDLED_VERSION).
        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CATALOG_VERSION, "0"));
        assertTrue(seeder.seedIfNeeded());
        assertEquals(81, database.catalogDao().countActiveSystemExercises());

        assertEquals(1, count("SELECT is_active FROM exercise WHERE id = '" + customId + "'"));
        assertEquals(1, count("SELECT COUNT(*) FROM exercise_muscle WHERE exercise_id = '"
                + customId + "' AND role = 'PRIMARY'"));
        assertEquals(1, count("SELECT COUNT(*) FROM exercise_muscle WHERE exercise_id = '"
                + customId + "' AND role = 'SECONDARY'"));
        assertEquals(1, count("SELECT COUNT(*) FROM exercise_equipment WHERE exercise_id = '"
                + customId + "'"));

        List<ExerciseSummary> visible = LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none().withQuery("Supino personalizado")));
        assertEquals(1, visible.size());
        assertEquals(customId, visible.get(0).id());

        AtomicReference<ExerciseDetail> detailRef = new AtomicReference<>();
        app.exercises.loadDetail(customId, detailRef::set, e -> { throw new AssertionError(e); });
        ExerciseDetail detail = detailRef.get();
        assertEquals(1, detail.primaryMuscles().size());
        assertEquals(1, detail.secondaryMuscles().size());
        assertEquals(Collections.singletonList(equipment.get(0).name()), detail.equipmentNames());
    }

    @Test
    public void reseedingKeepsUserOwnedTechniquesActive() throws Exception {
        AppContainer app = TestContainers.create(database);
        app.start();
        String userId = app.users.requireCurrentUserId();
        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO training_technique (id, owner_user_id, code, name, scope,"
                        + " counts_as_working_set, sort_order, is_active, created_at, updated_at)"
                        + " VALUES ('user-tech', '" + userId + "', 'UT1', 'Minha técnica', 'SET',"
                        + " 1, 99, 1, 100, 100)");

        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CATALOG_VERSION, "0"));
        assertTrue(seeder.seedIfNeeded());

        assertEquals(1, count("SELECT is_active FROM training_technique WHERE id = 'user-tech'"));
        assertEquals(100, count("SELECT updated_at FROM training_technique WHERE id = 'user-tech'"));
    }

    @Test
    public void upgradingFromVersionTwoToThreeAddsNewExercisesWhilePreservingUserCustomizations()
            throws Exception {
        // Seed a minimal v2 catalog first, add a custom user exercise, then upgrade to bundled v3.
        JSONObject v2 = new JSONObject(json);
        v2.put("version", 2);
        JSONArray trimmed = new JSONArray();
        JSONArray all = v2.getJSONArray("exercises");
        for (int i = 0; i < 55 && i < all.length(); i++) {
            trimmed.put(all.getJSONObject(i));
        }
        v2.put("exercises", trimmed);
        CatalogSeeder.Parsed parsedV2 = CatalogSeeder.parse(v2.toString(),
                TestContainers.FIXED_CLOCK.millis());
        database.runInTransaction(() -> {
            database.catalogDao().replaceSystemCatalog(parsedV2.muscles, parsedV2.equipment,
                    parsedV2.techniques, parsedV2.exercises, parsedV2.exerciseMuscles,
                    parsedV2.exerciseEquipment, parsedV2.now);
            database.metadataDao().put(new AppMetadataEntity(
                    AppMetadataEntity.KEY_CATALOG_VERSION, "2"));
        });
        assertEquals(55, database.catalogDao().countActiveSystemExercises());

        AppContainer app = TestContainers.create(database);
        app.users.ensureCurrentUser();
        List<MuscleGroup> groups = LiveDataTestUtil.getOrAwaitValue(app.exercises.observeMuscleGroups());
        List<Equipment> equipment = LiveDataTestUtil.getOrAwaitValue(app.exercises.observeEquipment());
        CustomExerciseDraft custom = CustomExerciseDraft.newExercise(app.ids);
        custom.rename("Supino v2 do usuário");
        custom.setPrimaryMuscles(Collections.singletonList(groups.get(0).subgroups().get(0).id()));
        custom.setEquipment(Collections.singletonList(equipment.get(0).id()));
        AtomicReference<String> customId = new AtomicReference<>();
        app.exercises.save(custom, customId::set, e -> { throw new AssertionError(e); });

        // Now run the bundled v3 seeder on top of stored catalog_version = "2".
        assertTrue(seeder.seedIfNeeded());
        assertEquals("3", database.metadataDao().get(AppMetadataEntity.KEY_CATALOG_VERSION));
        assertEquals(81, database.catalogDao().countActiveSystemExercises());
        assertEquals(1, count("SELECT is_active FROM exercise WHERE id = '" + customId.get() + "'"));
        assertEquals(1, count("SELECT COUNT(*) FROM exercise_muscle WHERE exercise_id = '"
                + customId.get() + "'"));

        // New v3 exercises are searchable by alias.
        List<ExerciseSummary> found = LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none().withQuery("rotação externa")));
        assertFalse(found.isEmpty());
    }

    @Test
    public void everyBundledExerciseHasUniqueCodeMetadataAndHonestNonWeightDefaults() throws Exception {
        CatalogSeeder.Parsed parsed = CatalogSeeder.parse(json, 0);
        Set<String> codes = new HashSet<>();
        for (ExerciseEntity e : parsed.exercises) {
            assertTrue("duplicate code " + e.code, codes.add(e.code));
            assertTrue("missing description " + e.code, e.description != null && !e.description.isEmpty());
            assertTrue("missing tips " + e.code, e.tips != null && !e.tips.isEmpty());
            assertTrue("missing mistakes " + e.code,
                    e.commonMistakes != null && !e.commonMistakes.isEmpty());
            if (!e.trackingType.usesWeight()) {
                assertEquals("non-weight must stay TOTAL: " + e.code,
                        io.github.thiagojosetj.gym.domain.model.LoadBasis.TOTAL, e.loadBasis);
                assertEquals("non-weight must keep 1 implement: " + e.code, 1, e.implementCount);
            }
        }
    }

    @Test
    public void seedIfNeededFailsFastWhenCatalogVersionDisagreesWithBundledVersion() throws Exception {
        JSONObject mismatched = new JSONObject(json);
        mismatched.put("version", CatalogSeeder.BUNDLED_VERSION - 1);
        byte[] payload = mismatched.toString().getBytes(StandardCharsets.UTF_8);
        CatalogSeeder mismatchedSeeder = new CatalogSeeder(
                database, () -> new ByteArrayInputStream(payload), TestContainers.FIXED_CLOCK);

        try {
            mismatchedSeeder.seedIfNeeded();
            org.junit.Assert.fail("Expected IllegalStateException when catalog version disagrees");
        } catch (IllegalStateException expected) {
            assertEquals(0, database.catalogDao().countActiveSystemExercises());
        }
    }

    @Test
    public void recoversFromCorruptCatalogVersionMetadataOnSeedAndRemoteApply() throws Exception {
        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CATALOG_VERSION, "not-a-number"));

        assertTrue(seeder.seedIfNeeded());
        assertEquals(81, database.catalogDao().countActiveSystemExercises());
        assertEquals(Integer.toString(CatalogSeeder.BUNDLED_VERSION),
                database.metadataDao().get(AppMetadataEntity.KEY_CATALOG_VERSION));

        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CATALOG_VERSION, "-2"));
        JSONObject v4 = new JSONObject(json);
        v4.put("version", CatalogSeeder.BUNDLED_VERSION + 1);
        assertTrue(seeder.applyRemoteCatalog(v4.toString()));
        assertEquals(Integer.toString(CatalogSeeder.BUNDLED_VERSION + 1),
                database.metadataDao().get(AppMetadataEntity.KEY_CATALOG_VERSION));
    }

    @Test
    public void parseTreatsExplicitJsonNullsAsNullAndRejectsInvalidEnumsImplementsAndDuplicateEquipment()
            throws Exception {
        JSONObject payload = new JSONObject(json);
        payload.put("version", CatalogSeeder.BUNDLED_VERSION + 1);
        JSONObject firstTech = payload.getJSONArray("techniques").getJSONObject(0);
        firstTech.put("description", JSONObject.NULL);
        firstTech.put("instructions", JSONObject.NULL);

        JSONObject firstExercise = payload.getJSONArray("exercises").getJSONObject(0);
        firstExercise.put("description", JSONObject.NULL);
        firstExercise.put("tips", JSONObject.NULL);
        firstExercise.put("commonMistakes", JSONObject.NULL);
        firstExercise.put("tracking", JSONObject.NULL);
        firstExercise.put("loadBasis", JSONObject.NULL);
        firstExercise.put("laterality", JSONObject.NULL);
        firstExercise.put("implements", JSONObject.NULL);

        CatalogSeeder.Parsed parsed = CatalogSeeder.parse(payload.toString(), 123L);
        assertEquals(null, parsed.techniques.get(0).description);
        assertEquals(null, parsed.techniques.get(0).instructions);
        ExerciseEntity parsedExercise = parsed.exercises.get(0);
        assertEquals(null, parsedExercise.description);
        assertEquals(null, parsedExercise.tips);
        assertEquals(null, parsedExercise.commonMistakes);
        assertEquals(io.github.thiagojosetj.gym.domain.model.TrackingType.WEIGHT_REPS,
                parsedExercise.trackingType);
        assertEquals(io.github.thiagojosetj.gym.domain.model.LoadBasis.TOTAL, parsedExercise.loadBasis);
        assertEquals(io.github.thiagojosetj.gym.domain.model.Laterality.BILATERAL,
                parsedExercise.laterality);
        assertEquals(1, parsedExercise.implementCount);

        JSONObject badTracking = new JSONObject(json);
        badTracking.getJSONArray("exercises").getJSONObject(0).put("tracking", "BOGUS");
        assertParseThrowsJsonException(badTracking);

        JSONObject badScope = new JSONObject(json);
        badScope.getJSONArray("techniques").getJSONObject(0).put("scope", "BOGUS");
        assertParseThrowsJsonException(badScope);

        JSONObject zeroVersion = new JSONObject(json);
        zeroVersion.put("version", 0);
        assertParseThrowsJsonException(zeroVersion);

        JSONObject zeroImplements = new JSONObject(json);
        zeroImplements.getJSONArray("exercises").getJSONObject(0).put("implements", 0);
        assertParseThrowsJsonException(zeroImplements);

        JSONObject duplicateEquip = new JSONObject(json);
        JSONArray equip = duplicateEquip.getJSONArray("exercises").getJSONObject(0).getJSONArray("equipment");
        String firstEquipCode = equip.getString(0);
        equip.put(firstEquipCode);
        assertParseThrowsJsonException(duplicateEquip);
    }

    private static void assertParseThrowsJsonException(JSONObject payload) {
        try {
            CatalogSeeder.parse(payload.toString(), 0L);
            org.junit.Assert.fail("Expected JSONException");
        } catch (JSONException expected) {
            assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
        }
    }
}
