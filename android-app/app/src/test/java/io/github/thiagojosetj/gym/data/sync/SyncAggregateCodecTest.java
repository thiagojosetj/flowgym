package io.github.thiagojosetj.gym.data.sync;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.domain.achievement.AchievementCategory;
import io.github.thiagojosetj.gym.domain.achievement.AchievementRuleType;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordType;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SyncAggregateCodecTest {

    private static final String USER_A = "user-codec-a";
    private static final String USER_B = "user-codec-b";

    private AppDatabase database;
    private SyncDao syncDao;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        syncDao = database.syncDao();
        MutableClock clock = new MutableClock(TestContainers.FIXED_CLOCK.instant());
        new CatalogSeeder(database, () -> context.getAssets().open(CatalogSeeder.ASSET_PATH), clock)
                .seedIfNeeded();
        insertUser(USER_A);
        insertUser(USER_B);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void protectsSystemAndOtherUsersCustomExercisesFromOverwrite() throws Exception {
        String systemId = database.exerciseDao().findSystemExercisesWithCode().get(0).id;
        String originalSystemName = syncDao.findExerciseAny(systemId).name;

        ExerciseEntity customA = new ExerciseEntity();
        customA.id = "ex-user-a";
        customA.ownerUserId = USER_A;
        customA.name = "Rosca de A";
        customA.searchText = "rosca de a";
        customA.trackingType = TrackingType.WEIGHT_REPS;
        customA.loadBasis = LoadBasis.TOTAL;
        customA.implementCount = 1;
        customA.laterality = Laterality.BILATERAL;
        customA.isActive = true;
        customA.createdAt = 1000L;
        customA.updatedAt = 1000L;
        syncDao.insertExercise(customA);

        JSONObject maliciousPayload = new JSONObject()
                .put("name", "Sequestrado por B")
                .put("searchText", "sequestrado por b");

        SyncAggregateCodec.applyCustomExerciseFromServer(
                syncDao, USER_B, systemId, 9L, 2000L, false, maliciousPayload);
        SyncAggregateCodec.applyCustomExerciseFromServer(
                syncDao, USER_B, "ex-user-a", 9L, 2000L, false, maliciousPayload);

        ExerciseEntity sysAfter = syncDao.findExerciseAny(systemId);
        assertNull(sysAfter.ownerUserId);
        assertEquals(originalSystemName, sysAfter.name);

        ExerciseEntity customAfter = syncDao.findExerciseAny("ex-user-a");
        assertEquals(USER_A, customAfter.ownerUserId);
        assertEquals("Rosca de A", customAfter.name);
    }

    @Test
    public void seedsBundledBioimpedanceDefinitionsAndSkipsUnknownOrDuplicateMetrics() throws Exception {
        String bodyFatId = BodyMetricDefinitionEntity.idFor(BioimpedanceMetric.BODY_FAT_PERCENT);
        JSONObject payload = new JSONObject()
                .put("measuredAt", 1000L)
                .put("localDate", "2026-09-21")
                .put("source", "MANUAL")
                .put("values", new JSONArray()
                        .put(new JSONObject()
                                .put("id", "v1")
                                .put("metricId", BodyMetricDefinitionEntity.BODY_WEIGHT_ID)
                                .put("value", 80_000.0))
                        .put(new JSONObject()
                                .put("id", "v2")
                                .put("metricId", BodyMetricDefinitionEntity.BODY_WEIGHT_ID)
                                .put("value", 81_000.0))
                        .put(new JSONObject()
                                .put("id", "v3")
                                .put("metricId", bodyFatId)
                                .put("value", 15.2))
                        .put(new JSONObject()
                                .put("id", "v4")
                                .put("metricId", "metric_future_99")
                                .put("value", 42.0)));

        SyncAggregateCodec.applyBodyMeasurementFromServer(
                syncDao, USER_A, "bm-sync-1", 1L, 1000L, false, payload);

        List<BodyMetricValueEntity> stored = syncDao.findBodyMetricValues("bm-sync-1");
        assertEquals(2, stored.size());
        Map<String, Double> byMetricId = new HashMap<>();
        for (BodyMetricValueEntity v : stored) {
            byMetricId.put(v.metricId, v.value);
        }
        assertEquals(80_000.0, byMetricId.get(BodyMetricDefinitionEntity.BODY_WEIGHT_ID), 0.001);
        assertEquals(15.2, byMetricId.get(bodyFatId), 0.001);
    }

    @Test
    public void deduplicatesRoutineSlotsByDayIndexOnServerHydration() throws Exception {
        JSONObject payload = new JSONObject()
                .put("name", "Rotina Sync")
                .put("kind", RoutineKind.CYCLE.name())
                .put("anchorDate", "2026-09-21")
                .put("slots", new JSONArray()
                        .put(new JSONObject().put("id", "slot-1").put("dayIndex", 0).put("label", "Dia A"))
                        .put(new JSONObject().put("id", "slot-2").put("dayIndex", 0).put("label", "Duplicado")));

        SyncAggregateCodec.applyRoutineFromServer(
                syncDao, USER_A, "rout-sync-1", 1L, 1000L, false, payload);

        List<RoutineSlotEntity> slots = syncDao.findRoutineSlots("rout-sync-1");
        assertEquals(1, slots.size());
        assertEquals("slot-1", slots.get(0).id);
        assertEquals("Dia A", slots.get(0).label);
    }

    @Test
    public void blocksCrossAccountLinksInSyncedEvents() throws Exception {
        WorkoutTemplateEntity tplA = new WorkoutTemplateEntity();
        tplA.id = "tpl-a";
        tplA.ownerUserId = USER_A;
        tplA.name = "Template A";
        tplA.origin = TemplateOrigin.CREATED;
        tplA.createdAt = 1000L;
        tplA.updatedAt = 1000L;
        tplA.syncStatus = SyncStatus.SYNCED;
        syncDao.insertTemplate(tplA);

        WorkoutSessionEntity sessA = new WorkoutSessionEntity();
        sessA.id = "sess-a";
        sessA.ownerUserId = USER_A;
        sessA.name = "Sessão A";
        sessA.status = SessionStatus.COMPLETED;
        sessA.startedAt = 1000L;
        sessA.endedAt = 2000L;
        sessA.timeZone = "UTC";
        sessA.localDate = "2026-09-21";
        sessA.createdAt = 1000L;
        sessA.updatedAt = 2000L;
        sessA.syncStatus = SyncStatus.SYNCED;
        syncDao.insertSession(sessA);

        RoutineEntity routB = new RoutineEntity();
        routB.id = "rout-b";
        routB.ownerUserId = USER_B;
        routB.name = "Rotina B";
        routB.kind = RoutineKind.CYCLE;
        routB.anchorDate = "2026-09-21";
        routB.createdAt = 1000L;
        routB.updatedAt = 1000L;
        routB.syncStatus = SyncStatus.SYNCED;
        syncDao.insertRoutine(routB);

        SyncAggregateCodec.applyRoutineAdjustmentFromServer(
                syncDao, USER_B, "adj-cross-sync",
                new JSONObject()
                        .put("routineId", "rout-b")
                        .put("kind", RoutineAdjustment.Kind.SUBSTITUTE.name())
                        .put("effectiveDate", "2026-09-21")
                        .put("days", 0)
                        .put("templateId", "tpl-a")
                        .put("sessionId", "sess-a")
                        .put("createdAt", 2500L));
        assertNotNull(syncDao.findRoutineAdjustmentById("adj-cross-sync"));
        assertNull(syncDao.findRoutineAdjustmentById("adj-cross-sync").templateId);
        assertNull(syncDao.findRoutineAdjustmentById("adj-cross-sync").sessionId);

        String sysExId = database.exerciseDao().findSystemExercisesWithCode().get(0).id;
        SyncAggregateCodec.applyPersonalRecordFromServer(
                syncDao, USER_B, "pr-cross-sync",
                new JSONObject()
                        .put("exerciseId", sysExId)
                        .put("recordType", PersonalRecordType.MAX_WEIGHT.name())
                        .put("value", 100_000L)
                        .put("loadBasis", LoadBasis.TOTAL.name())
                        .put("sessionId", "sess-a")
                        .put("achievedAt", 2500L));
        assertNull("PR referencing another local user's session must not hydrate",
                syncDao.findPersonalRecordById("pr-cross-sync"));

        AchievementDefinitionEntity def = new AchievementDefinitionEntity();
        def.id = "ach-def-1";
        def.ownerUserId = null;
        def.code = "TEST_SESSIONS";
        def.category = AchievementCategory.EXPERIENCE;
        def.name = "Teste";
        def.description = "Desc";
        def.iconKey = "icon";
        def.ruleType = AchievementRuleType.TOTAL_SESSIONS;
        def.sortOrder = 1;
        def.isActive = true;
        database.achievementDao().insertDefinitions(Collections.singletonList(def));

        AchievementTierEntity matchedTier = new AchievementTierEntity();
        matchedTier.id = "ach-tier-1";
        matchedTier.definitionId = def.id;
        matchedTier.level = 1;
        matchedTier.name = "Bronze";
        matchedTier.threshold = 1L;
        database.achievementDao().insertTiers(Collections.singletonList(matchedTier));

        SyncAggregateCodec.applyUserAchievementFromServer(
                syncDao, USER_B, "ua-cross-sync",
                new JSONObject()
                        .put("definitionId", def.id)
                        .put("tierId", matchedTier.id)
                        .put("unlockedAt", 2500L)
                        .put("sessionId", "sess-a"));
        assertTrue(syncDao.findUserAchievementById("ua-cross-sync") != null);
        assertNull(syncDao.findUserAchievementById("ua-cross-sync").sessionId);
    }

    @Test
    public void rejectsNonNumericNullableFieldsAndInvalidEnumsWithJsonException() throws Exception {
        JSONObject badDeletedAt = new JSONObject()
                .put("name", "Treino Corrompido")
                .put("deletedAt", "corrupt");
        try {
            SyncAggregateCodec.applyTemplateFromServer(
                    syncDao, USER_A, "tpl-bad-long", 1L, 1000L, false, badDeletedAt);
            org.junit.Assert.fail("Expected JSONException for non-numeric deletedAt");
        } catch (JSONException expected) {
            assertNull(syncDao.findTemplateAny("tpl-bad-long", USER_A));
        }

        String sysExId = database.exerciseDao().findSystemExercisesWithCode().get(0).id;
        JSONObject badReps = new JSONObject()
                .put("name", "Sessão Corrompida")
                .put("status", "COMPLETED")
                .put("startedAt", 1000L)
                .put("localDate", "2026-09-21")
                .put("exercises", new JSONArray().put(new JSONObject()
                        .put("id", "se-bad")
                        .put("exerciseId", sysExId)
                        .put("exerciseName", "Supino")))
                .put("sets", new JSONArray().put(new JSONObject()
                        .put("id", "set-bad")
                        .put("sessionExerciseId", "se-bad")
                        .put("reps", "bad")));
        try {
            SyncAggregateCodec.applySessionFromServer(
                    syncDao, USER_A, "sess-bad-int", 1L, 1000L, false, badReps);
            org.junit.Assert.fail("Expected JSONException for non-numeric reps");
        } catch (JSONException expected) {
            assertTrue(syncDao.findSessionSets("sess-bad-int").isEmpty());
        }

        JSONObject badOrigin = new JSONObject()
                .put("name", "Treino Enum Inválido")
                .put("origin", "FUTURE_UNKNOWN");
        try {
            SyncAggregateCodec.applyTemplateFromServer(
                    syncDao, USER_A, "tpl-bad-enum", 1L, 1000L, false, badOrigin);
            org.junit.Assert.fail("Expected JSONException for invalid origin enum");
        } catch (JSONException expected) {
            assertNull(syncDao.findTemplateAny("tpl-bad-enum", USER_A));
        }

        JSONObject nullOrigin = new JSONObject()
                .put("name", "Treino Nulo Seguro")
                .put("origin", JSONObject.NULL);
        SyncAggregateCodec.applyTemplateFromServer(
                syncDao, USER_A, "tpl-null-origin", 1L, 1000L, false, nullOrigin);
        assertEquals(TemplateOrigin.CREATED, syncDao.findTemplateAny("tpl-null-origin", USER_A).origin);
    }

    @Test
    public void skipsCrossAccountExercisesAndOrphanSetsWhenHydratingTemplatesAndSessions()
            throws Exception {
        ExerciseEntity customA = new ExerciseEntity();
        customA.id = "ex-only-a";
        customA.ownerUserId = USER_A;
        customA.name = "Exercício Exclusivo de A";
        customA.searchText = "exercicio exclusivo de a";
        customA.trackingType = TrackingType.WEIGHT_REPS;
        customA.loadBasis = LoadBasis.TOTAL;
        customA.implementCount = 1;
        customA.laterality = Laterality.BILATERAL;
        customA.isActive = true;
        customA.createdAt = 1000L;
        customA.updatedAt = 1000L;
        syncDao.insertExercise(customA);

        String sysExId = database.exerciseDao().findSystemExercisesWithCode().get(0).id;

        JSONObject tplPayload = new JSONObject()
                .put("name", "Treino Híbrido")
                .put("exercises", new JSONArray()
                        .put(new JSONObject().put("id", "te-ok").put("exerciseId", sysExId))
                        .put(new JSONObject().put("id", "te-foreign").put("exerciseId", "ex-only-a")))
                .put("sets", new JSONArray()
                        .put(new JSONObject().put("id", "ts-ok").put("templateExerciseId", "te-ok"))
                        .put(new JSONObject().put("id", "ts-orphan").put("templateExerciseId", "te-foreign")));

        SyncAggregateCodec.applyTemplateFromServer(
                syncDao, USER_B, "tpl-b-iso", 1L, 2000L, false, tplPayload);

        List<TemplateExerciseEntity> tplExercises = syncDao.findTemplateExercises("tpl-b-iso");
        assertEquals(1, tplExercises.size());
        assertEquals("te-ok", tplExercises.get(0).id);
        List<TemplateSetEntity> tplSets = syncDao.findTemplateSets("tpl-b-iso");
        assertEquals(1, tplSets.size());
        assertEquals("ts-ok", tplSets.get(0).id);

        JSONObject sessPayload = new JSONObject()
                .put("name", "Sessão Híbrida")
                .put("status", "COMPLETED")
                .put("startedAt", 1000L)
                .put("localDate", "2026-09-21")
                .put("exercises", new JSONArray()
                        .put(new JSONObject()
                                .put("id", "se-ok")
                                .put("exerciseId", sysExId)
                                .put("exerciseName", "Supino"))
                        .put(new JSONObject()
                                .put("id", "se-foreign")
                                .put("exerciseId", "ex-only-a")
                                .put("exerciseName", "Exclusivo A")))
                .put("sets", new JSONArray()
                        .put(new JSONObject().put("id", "sl-ok").put("sessionExerciseId", "se-ok"))
                        .put(new JSONObject().put("id", "sl-orphan").put("sessionExerciseId", "se-foreign")));

        SyncAggregateCodec.applySessionFromServer(
                syncDao, USER_B, "sess-b-iso", 1L, 2000L, false, sessPayload);

        List<SessionExerciseEntity> sessExercises = syncDao.findSessionExercises("sess-b-iso");
        assertEquals(1, sessExercises.size());
        assertEquals("se-ok", sessExercises.get(0).id);
        List<SetLogEntity> sessSets = syncDao.findSessionSets("sess-b-iso");
        assertEquals(1, sessSets.size());
        assertEquals("sl-ok", sessSets.get(0).id);
    }

    private void insertUser(String userId) {
        UserProfileEntity user = new UserProfileEntity();
        user.id = userId;
        user.isLocal = false;
        user.remoteUserId = userId;
        user.createdAt = 1000L;
        user.updatedAt = 1000L;
        database.userProfileDao().insert(user);
    }
}
