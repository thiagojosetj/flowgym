package io.github.thiagojosetj.gym.data.sync;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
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
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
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
