package io.github.thiagojosetj.gym.data.repository;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.domain.export.UserDataExport;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.Summary;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordType;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class)
public class ExportRepositoryTest {

    @Test
    public void exportsOnlyCurrentUserActiveAndCompletedDataAsValidJsonAndCsv() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userA = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        String userB = "user-other";
        SyncDao syncDao = container.database.syncDao();

        UserProfileEntity profileB = new UserProfileEntity();
        profileB.id = userB;
        profileB.isLocal = true;
        profileB.displayName = "Outro Usuário";
        profileB.createdAt = 100L;
        profileB.updatedAt = 100L;
        container.database.userProfileDao().insert(profileB);

        container.database.userSettingDao().upsert(new UserSettingEntity(
                userA, UserSettingEntity.KEY_WEIGHT_UNIT, WeightUnit.POUND.name(), 50L));
        container.database.userSettingDao().upsert(new UserSettingEntity(
                userB, UserSettingEntity.KEY_REST_DEFAULT_SECONDS, "999", 50L));

        String systemExId = container.database.exerciseDao().findSystemExercisesWithCode().get(0).id;
        insertCustomExercise(syncDao, "ex-a", userA, "Rosca Autoral", null);
        insertCustomExercise(syncDao, "ex-a-del", userA, "Excluído Autoral", 999L);
        insertCustomExercise(syncDao, "ex-b", userB, "Exercício B", null);

        insertTemplate(syncDao, "tpl-a", userA, "Push A", systemExId, null);
        insertTemplate(syncDao, "tpl-a-del", userA, "Push Excluído", systemExId, 999L);
        insertTemplate(syncDao, "tpl-b", userB, "Push B", systemExId, null);

        insertSession(syncDao, "s-comp", userA, "tpl-a", "Push A", SessionStatus.COMPLETED, null, systemExId, 20_000L);
        insertSession(syncDao, "s-act", userA, "tpl-a", "Sessão Ativa", SessionStatus.ACTIVE, null, systemExId, 25_000L);
        insertSession(syncDao, "s-disc", userA, "tpl-a", "Sessão Descartada", SessionStatus.DISCARDED, null, systemExId, 30_000L);
        insertSession(syncDao, "s-del", userA, "tpl-a", "Sessão Excluída", SessionStatus.COMPLETED, 999L, systemExId, 35_000L);
        insertSession(syncDao, "s-b", userB, "tpl-b", "Sessão B", SessionStatus.COMPLETED, null, systemExId, 40_000L);

        insertBodyMeasurement(syncDao, "bm-a", userA, 80_500.0, null);
        insertBodyMeasurement(syncDao, "bm-a-del", userA, 90_000.0, 999L);
        insertBodyMeasurement(syncDao, "bm-b", userB, 70_000.0, null);

        insertPersonalRecord(syncDao, "pr-a", userA, systemExId, "s-comp");
        insertPersonalRecord(syncDao, "pr-b", userB, systemExId, "s-b");

        insertRoutine(syncDao, "r-a", userA, "Ciclo A", "tpl-a", "s-comp", null);
        insertRoutine(syncDao, "r-a-del", userA, "Ciclo Excluído", "tpl-a", "s-comp", 999L);
        insertRoutine(syncDao, "r-b", userB, "Ciclo B", "tpl-b", "s-b", null);

        insertGoal(syncDao, "g-a", userA, 4, null);
        insertGoal(syncDao, "g-a-del", userA, 6, 999L);
        insertGoal(syncDao, "g-b", userB, 5, null);

        String defId = container.database.achievementDao().findActiveDefinitions().get(0).id;
        String tierId = container.database.achievementDao().findAllTiers().get(0).id;
        insertAchievement(syncDao, "ua-a", userA, defId, tierId, "s-comp");
        insertAchievement(syncDao, "ua-b", userB, defId, tierId, "s-b");

        UserDataExport snapshot = container.export.buildExportSync();
        assertEquals(WeightUnit.POUND, snapshot.displayWeightUnit());
        assertEquals(1, snapshot.customExercises().size());
        assertEquals("Rosca Autoral", snapshot.customExercises().get(0).name());
        assertEquals(1, snapshot.templates().size());
        assertEquals("Push A", snapshot.templates().get(0).name());
        assertEquals(1, snapshot.completedSessions().size());
        assertEquals("s-comp", snapshot.completedSessions().get(0).id());
        assertEquals(1, snapshot.bodyMeasurements().size());
        assertEquals(80_500.0, snapshot.bodyMeasurements().get(0).values().get(0).value(), 0.001);
        assertEquals(1, snapshot.personalRecords().size());
        assertEquals("pr-a", snapshot.personalRecords().get(0).id());
        assertEquals(1, snapshot.routines().size());
        assertEquals("Ciclo A", snapshot.routines().get(0).name());
        assertEquals(1, snapshot.goals().size());
        assertEquals(4, snapshot.goals().get(0).target());
        assertEquals(1, snapshot.achievements().size());

        ByteArrayOutputStream jsonOut = new ByteArrayOutputStream();
        AtomicReference<Summary> jsonSummary = new AtomicReference<>();
        AtomicReference<Throwable> jsonErr = new AtomicReference<>();
        container.export.exportJson(() -> jsonOut, jsonSummary::set, jsonErr::set);
        assertNull(jsonErr.get());
        assertNotNull(jsonSummary.get());
        assertEquals(1, jsonSummary.get().completedSessionsCount());

        JSONObject parsed = new JSONObject(jsonOut.toString(StandardCharsets.UTF_8));
        assertEquals(1, parsed.getInt("schemaVersion"));
        JSONArray sessionsJson = parsed.getJSONArray("completedSessions");
        assertEquals(1, sessionsJson.length());
        assertEquals("Push A", sessionsJson.getJSONObject(0).getString("name"));
        assertFalse(jsonOut.toString(StandardCharsets.UTF_8).contains("Sessão Ativa"));
        assertFalse(jsonOut.toString(StandardCharsets.UTF_8).contains("Sessão Descartada"));
        assertFalse(jsonOut.toString(StandardCharsets.UTF_8).contains("Sessão Excluída"));
        assertFalse(jsonOut.toString(StandardCharsets.UTF_8).contains("Sessão B"));

        ByteArrayOutputStream csvOut = new ByteArrayOutputStream();
        AtomicReference<Summary> csvSummary = new AtomicReference<>();
        AtomicReference<Throwable> csvErr = new AtomicReference<>();
        container.export.exportCsv(() -> csvOut, csvSummary::set, csvErr::set);
        assertNull(csvErr.get());
        assertNotNull(csvSummary.get());
        String csv = csvOut.toString(StandardCharsets.UTF_8);
        assertTrue(csv.contains("Push A"));
        assertTrue(csv.contains(",20000,44.09,lb,"));
        assertFalse(csv.contains("Sessão Ativa"));
        assertFalse(csv.contains("Sessão Descartada"));
        assertFalse(csv.contains("Sessão B"));

        ByteArrayOutputStream bodyCsvOut = new ByteArrayOutputStream();
        AtomicReference<Summary> bodyCsvSummary = new AtomicReference<>();
        AtomicReference<Throwable> bodyCsvErr = new AtomicReference<>();
        container.export.exportBodyMeasurementsCsv(() -> bodyCsvOut, bodyCsvSummary::set, bodyCsvErr::set);
        assertNull(bodyCsvErr.get());
        assertEquals(1, bodyCsvSummary.get().bodyMeasurementsCount());
        String bodyCsv = bodyCsvOut.toString(StandardCharsets.UTF_8);
        assertTrue(bodyCsv.contains("bm-a,2026-09-21,1000,MANUAL,,80500,177.47,lb,"));
        assertFalse(bodyCsv.contains("bm-a-del"));
        assertFalse(bodyCsv.contains("bm-b"));
    }

    private static void insertCustomExercise(
            SyncDao syncDao, String id, String userId, String name, Long deletedAt) {
        ExerciseEntity e = new ExerciseEntity();
        e.id = id;
        e.ownerUserId = userId;
        e.name = name;
        e.searchText = name.toLowerCase();
        e.trackingType = TrackingType.WEIGHT_REPS;
        e.loadBasis = LoadBasis.TOTAL;
        e.implementCount = 1;
        e.laterality = Laterality.BILATERAL;
        e.isActive = deletedAt == null;
        e.createdAt = 100L;
        e.updatedAt = 100L;
        e.deletedAt = deletedAt;
        e.syncStatus = SyncStatus.PENDING;
        syncDao.insertExercise(e);
    }

    private static void insertTemplate(
            SyncDao syncDao, String id, String userId, String name, String exId, Long deletedAt) {
        WorkoutTemplateEntity t = new WorkoutTemplateEntity();
        t.id = id;
        t.ownerUserId = userId;
        t.name = name;
        t.origin = TemplateOrigin.CREATED;
        t.createdAt = 100L;
        t.updatedAt = 100L;
        t.deletedAt = deletedAt;
        t.syncStatus = SyncStatus.PENDING;
        syncDao.insertTemplate(t);

        TemplateExerciseEntity te = new TemplateExerciseEntity();
        te.id = id + "-te";
        te.templateId = id;
        te.exerciseId = exId;
        te.position = 0;
        te.restSeconds = 90;
        te.sideMode = SideMode.COMBINED;
        syncDao.insertTemplateExercises(Collections.singletonList(te));

        TemplateSetEntity ts = new TemplateSetEntity();
        ts.id = id + "-ts";
        ts.templateExerciseId = te.id;
        ts.position = 0;
        ts.targetRepsMin = 10;
        ts.targetRepsMax = 10;
        syncDao.insertTemplateSets(Collections.singletonList(ts));
    }

    private static void insertSession(
            SyncDao syncDao, String id, String userId, String tplId, String name,
            SessionStatus status, Long deletedAt, String exId, long weightGrams) {
        WorkoutSessionEntity s = new WorkoutSessionEntity();
        s.id = id;
        s.ownerUserId = userId;
        s.templateId = tplId;
        s.name = name;
        s.status = status;
        s.startedAt = 1000L;
        s.endedAt = status == SessionStatus.ACTIVE ? null : 2000L;
        s.timeZone = "America/Sao_Paulo";
        s.localDate = "2026-09-21";
        s.totalPausedMs = 0L;
        s.createdAt = 1000L;
        s.updatedAt = 2000L;
        s.deletedAt = deletedAt;
        s.syncStatus = SyncStatus.PENDING;
        syncDao.insertSession(s);

        SessionExerciseEntity se = new SessionExerciseEntity();
        se.id = id + "-se";
        se.sessionId = id;
        se.exerciseId = exId;
        se.position = 0;
        se.exerciseName = "Supino";
        se.trackingType = TrackingType.WEIGHT_REPS;
        se.loadBasis = LoadBasis.TOTAL;
        se.implementCount = 1;
        se.laterality = Laterality.BILATERAL;
        se.sideMode = SideMode.COMBINED;
        se.restSeconds = 90;
        syncDao.insertSessionExercises(Collections.singletonList(se));

        SetLogEntity sl = new SetLogEntity();
        sl.id = id + "-sl";
        sl.sessionExerciseId = se.id;
        sl.position = 0;
        sl.plannedRestSeconds = 90;
        sl.weightGrams = weightGrams;
        sl.reps = 10;
        sl.status = SetStatus.COMPLETED;
        sl.completedAt = 1500L;
        syncDao.insertSetLogs(Collections.singletonList(sl));
    }

    private static void insertBodyMeasurement(
            SyncDao syncDao, String id, String userId, double grams, Long deletedAt) {
        BodyMeasurementEntity m = new BodyMeasurementEntity();
        m.id = id;
        m.ownerUserId = userId;
        m.measuredAt = 1000L;
        m.localDate = "2026-09-21";
        m.source = "MANUAL";
        m.createdAt = 1000L;
        m.updatedAt = 1000L;
        m.deletedAt = deletedAt;
        m.syncStatus = SyncStatus.PENDING;
        syncDao.insertBodyMeasurement(m);

        BodyMetricValueEntity v = new BodyMetricValueEntity();
        v.id = id + "-v";
        v.measurementId = id;
        v.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
        v.value = grams;
        syncDao.insertBodyMetricValues(Collections.singletonList(v));
    }

    private static void insertPersonalRecord(
            SyncDao syncDao, String id, String userId, String exId, String sessionId) {
        PersonalRecordEntity pr = new PersonalRecordEntity();
        pr.id = id;
        pr.ownerUserId = userId;
        pr.exerciseId = exId;
        pr.recordType = PersonalRecordType.MAX_WEIGHT;
        pr.value = 20_000L;
        pr.reps = 10;
        pr.loadBasis = LoadBasis.TOTAL;
        pr.sessionId = sessionId;
        pr.achievedAt = 2000L;
        pr.isBaseline = true;
        pr.syncStatus = SyncStatus.PENDING;
        syncDao.insertPersonalRecordIfAbsent(pr);
    }

    private static void insertRoutine(
            SyncDao syncDao, String id, String userId, String name,
            String tplId, String sessionId, Long deletedAt) {
        RoutineEntity r = new RoutineEntity();
        r.id = id;
        r.ownerUserId = userId;
        r.name = name;
        r.kind = RoutineKind.CYCLE;
        r.anchorDate = "2026-09-21";
        r.isActive = deletedAt == null;
        r.reminderEnabled = false;
        r.reminderTime = "07:00";
        r.reminderLeadMinutes = 0;
        r.createdAt = 100L;
        r.updatedAt = 100L;
        r.deletedAt = deletedAt;
        r.syncStatus = SyncStatus.PENDING;
        syncDao.insertRoutine(r);

        RoutineSlotEntity slot = new RoutineSlotEntity();
        slot.id = id + "-slot";
        slot.routineId = id;
        slot.dayIndex = 0;
        slot.templateId = tplId;
        syncDao.insertRoutineSlots(Collections.singletonList(slot));

        RoutineAdjustmentEntity adj = new RoutineAdjustmentEntity();
        adj.id = id + "-adj";
        adj.routineId = id;
        adj.kind = RoutineAdjustment.Kind.SUBSTITUTE;
        adj.effectiveDate = "2026-09-21";
        adj.templateId = tplId;
        adj.sessionId = sessionId;
        adj.createdAt = 150L;
        adj.syncStatus = SyncStatus.PENDING;
        syncDao.insertRoutineAdjustmentIfAbsent(adj);
    }

    private static void insertGoal(SyncDao syncDao, String id, String userId, int target, Long deletedAt) {
        GoalEntity g = new GoalEntity();
        g.id = id;
        g.ownerUserId = userId;
        g.kind = GoalKind.SESSIONS_PER_WEEK;
        g.target = target;
        g.startsOn = "2026-09-21";
        g.isActive = deletedAt == null;
        g.createdAt = 100L;
        g.updatedAt = 100L;
        g.deletedAt = deletedAt;
        g.syncStatus = SyncStatus.PENDING;
        syncDao.insertGoal(g);
    }

    private static void insertAchievement(
            SyncDao syncDao, String id, String userId, String defId, String tierId, String sessionId) {
        UserAchievementEntity ua = new UserAchievementEntity();
        ua.id = id;
        ua.ownerUserId = userId;
        ua.definitionId = defId;
        ua.tierId = tierId;
        ua.unlockedAt = 2000L;
        ua.sessionId = sessionId;
        ua.syncStatus = SyncStatus.PENDING;
        syncDao.insertUserAchievementIfAbsent(ua);
    }
}
