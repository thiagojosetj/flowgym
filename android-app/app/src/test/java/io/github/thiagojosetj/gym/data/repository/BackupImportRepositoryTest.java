package io.github.thiagojosetj.gym.data.repository;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.export.BackupImportReport;
import io.github.thiagojosetj.gym.domain.export.UserDataExport;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedAchievement;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedBodyMeasurement;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedBodyMetricValue;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedExercise;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedGoal;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedPersonalRecord;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedRoutine;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedRoutineAdjustment;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedRoutineSlot;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSession;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSessionExercise;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSessionGroup;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSetLog;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplate;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplateExercise;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplateGroup;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplateSet;
import io.github.thiagojosetj.gym.domain.export.UserDataJsonExporter;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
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
public class BackupImportRepositoryTest {

    @Test
    public void roundTripsFullBackupIntoCleanUserAndRestoresDropSetHierarchy() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userA = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        seedRichUser(container, syncDao, userA);

        UserDataExport original = container.export.buildExportSync();
        String json = UserDataJsonExporter.toJson(original);

        // Wipe source user and reset onto a clean fresh account to simulate restoring onto a new device.
        String restoredUser = "user-restored";
        syncDao.wipeUserData(userA);
        createUserAndSelect(container, restoredUser);

        AtomicReference<UserDataExport> inspected = new AtomicReference<>();
        AtomicReference<Throwable> inspectErr = new AtomicReference<>();
        container.export.inspectJsonBackup(
                () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)),
                inspected::set,
                inspectErr::set);
        assertNull(inspectErr.get());
        assertNotNull(inspected.get());

        AtomicReference<BackupImportReport> reportRef = new AtomicReference<>();
        AtomicReference<Throwable> importErr = new AtomicReference<>();
        container.export.importJsonBackup(inspected.get(), reportRef::set, importErr::set);
        assertNull(importErr.get());

        BackupImportReport report = reportRef.get();
        assertNotNull(report);
        assertEquals(1, report.customExercisesImported());
        assertEquals(1, report.templatesImported());
        assertEquals(1, report.sessionsImported());
        assertEquals(1, report.bodyMeasurementsImported());
        assertEquals(1, report.routinesImported());
        assertEquals(1, report.goalsImported());
        assertEquals(1, report.personalRecordsImported());
        assertEquals(1, report.achievementsImported());
        assertEquals(1, report.settingsImported());
        assertEquals(0, report.skippedUnresolved());

        // Verify drop-set parent/child relationship and bioimpedance survive DB round-trip.
        List<SetLogEntity> restoredSets = syncDao.findSessionSets("sess-rich");
        assertEquals(2, restoredSets.size());
        SetLogEntity parent = restoredSets.get(0);
        SetLogEntity drop = restoredSets.get(1);
        assertNull(parent.parentSetId);
        assertEquals(22_000L, parent.weightGrams.longValue());
        assertEquals(parent.id, drop.parentSetId);
        assertEquals(16_000L, drop.weightGrams.longValue());

        List<BodyMetricValueEntity> restoredMetrics = syncDao.findBodyMetricValues("bm-rich");
        assertEquals(2, restoredMetrics.size());

        RoutineAdjustmentEntity restoredAdj = syncDao.findRoutineAdjustmentById("adj-rich");
        assertNotNull(restoredAdj);
        assertEquals("sess-rich", restoredAdj.sessionId);

        assertEquals(WeightUnit.POUND.name(),
                syncDao.findUserSetting(restoredUser, UserSettingEntity.KEY_WEIGHT_UNIT).value);
    }

    @Test
    public void reimportingSameBackupIsIdempotentAndPreservesLocalEdits() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userA = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        seedRichUser(container, syncDao, userA);
        UserDataExport backup = container.export.buildExportSync();

        // Change local setting & session note after export to prove non-destructive merge does NOT overwrite.
        syncDao.upsertUserSetting(new UserSettingEntity(
                userA, UserSettingEntity.KEY_WEIGHT_UNIT, WeightUnit.KILOGRAM.name(), 9999L));

        BackupImportReport secondRun = container.export.importBackupSync(backup);
        assertEquals(0, secondRun.totalImported());
        assertTrue(secondRun.skippedExisting() >= 9);
        assertEquals(WeightUnit.KILOGRAM.name(),
                syncDao.findUserSetting(userA, UserSettingEntity.KEY_WEIGHT_UNIT).value);
    }

    @Test
    public void doesNotClobberExistingActiveRoutineOrActiveGoalAndHandlesDanglingTemplate() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        // Seed existing active routine and active goal on the target device.
        RoutineEntity existingRoutine = new RoutineEntity();
        existingRoutine.id = "r-existing";
        existingRoutine.ownerUserId = userId;
        existingRoutine.name = "Minha Rotina Atual";
        existingRoutine.kind = RoutineKind.WEEKLY;
        existingRoutine.anchorDate = "2026-09-21";
        existingRoutine.isActive = true;
        existingRoutine.createdAt = 10L;
        existingRoutine.updatedAt = 10L;
        existingRoutine.syncStatus = SyncStatus.PENDING;
        syncDao.insertRoutine(existingRoutine);

        GoalEntity existingGoal = new GoalEntity();
        existingGoal.id = "g-existing";
        existingGoal.ownerUserId = userId;
        existingGoal.kind = GoalKind.SESSIONS_PER_WEEK;
        existingGoal.target = 3;
        existingGoal.startsOn = "2026-09-21";
        existingGoal.isActive = true;
        existingGoal.createdAt = 10L;
        existingGoal.updatedAt = 10L;
        existingGoal.syncStatus = SyncStatus.PENDING;
        syncDao.insertGoal(existingGoal);

        String sysExId = container.database.exerciseDao().findSystemExercisesWithCode().get(0).id;
        UserDataExport incoming = new UserDataExport(
                UserDataExport.SCHEMA_VERSION,
                2000L,
                "2026-09-21",
                WeightUnit.KILOGRAM,
                null,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.singletonList(new ExportedSession(
                        "sess-orphan-tpl",
                        "tpl-missing",
                        "Treino Avulso",
                        "2026-09-20",
                        "America/Sao_Paulo",
                        1000L,
                        2000L,
                        0L,
                        4,
                        null,
                        null,
                        null,
                        Collections.emptyList(),
                        Collections.singletonList(new ExportedSessionExercise(
                                0,
                                sysExId,
                                "Supino",
                                null,
                                TrackingType.WEIGHT_REPS,
                                LoadBasis.TOTAL,
                                1,
                                Laterality.BILATERAL,
                                SideMode.COMBINED,
                                90,
                                null,
                                null,
                                null,
                                Collections.singletonList(new ExportedSetLog(
                                        1, 0, null, false, 8, 10, 60000L, null, 90,
                                        60000L, 10, null, null, null, SetStatus.COMPLETED, 1800L, null)))))),
                Collections.singletonList(new ExportedBodyMeasurement(
                        "bm-unknown",
                        "2026-09-20",
                        1500L,
                        "MANUAL",
                        null,
                        null,
                        Arrays.asList(
                                new ExportedBodyMetricValue("body_weight", "Peso corporal", "g", 80_000.0),
                                new ExportedBodyMetricValue("unknown_future_metric", "Desconhecida", "%", 10.0)))),
                Collections.emptyList(),
                Collections.singletonList(new ExportedRoutine(
                        "r-imported",
                        "Importada Ativa",
                        RoutineKind.CYCLE,
                        "2026-09-21",
                        true,
                        false,
                        "07:00",
                        15,
                        Collections.emptyList(),
                        Collections.emptyList())),
                Collections.singletonList(new ExportedGoal(
                        "g-imported", GoalKind.SESSIONS_PER_WEEK, 5, "2026-09-21", null, true)),
                Collections.singletonList(new ExportedAchievement(
                        "UNKNOWN_BADGE_CODE", "Desconhecida", 1, "Bronze", 2000L, null)));

        BackupImportReport report = container.export.importBackupSync(incoming);

        assertEquals(1, report.sessionsImported());
        assertEquals(1, report.routinesImported());
        assertEquals(1, report.goalsImported());
        assertEquals(1, report.bodyMeasurementsImported());
        assertEquals(0, report.achievementsImported());
        assertEquals(2, report.skippedUnresolved()); // unknown_future_metric + UNKNOWN_BADGE_CODE

        WorkoutSessionEntity importedSession = syncDao.findSessionAny("sess-orphan-tpl", userId);
        assertNotNull(importedSession);
        assertNull(importedSession.templateId);

        assertFalse(syncDao.findRoutineAny("r-imported", userId).isActive);
        assertTrue(syncDao.findRoutineAny("r-existing", userId).isActive);

        assertFalse(syncDao.findGoalAny("g-imported", userId).isActive);
        assertTrue(syncDao.findGoalAny("g-existing", userId).isActive);
    }

    @Test
    public void deduplicatesRoutineSlotsAndBodyMetricValuesWithoutCrashing() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        UserDataExport incoming = new UserDataExport(
                UserDataExport.SCHEMA_VERSION,
                2000L,
                "2026-09-21",
                WeightUnit.KILOGRAM,
                null,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.singletonList(new ExportedBodyMeasurement(
                        "bm-dup",
                        "2026-09-21",
                        2000L,
                        "MANUAL",
                        null,
                        null,
                        Arrays.asList(
                                new ExportedBodyMetricValue("body_weight", "Peso corporal", "g", 80_000.0),
                                new ExportedBodyMetricValue("body_weight", "Peso corporal", "g", 81_000.0)))),
                Collections.emptyList(),
                Collections.singletonList(new ExportedRoutine(
                        "rout-dup",
                        "Rotina Duplicada",
                        RoutineKind.CYCLE,
                        "2026-09-21",
                        false,
                        false,
                        "07:00",
                        15,
                        Arrays.asList(
                                new ExportedRoutineSlot(0, null, "Dia A"),
                                new ExportedRoutineSlot(0, null, "Dia A Duplicado")),
                        Collections.emptyList())),
                Collections.emptyList(),
                Collections.emptyList());

        BackupImportReport report = container.export.importBackupSync(incoming);

        assertEquals(1, report.routinesImported());
        assertEquals(1, report.bodyMeasurementsImported());
        assertEquals(2, report.skippedUnresolved());
        assertEquals(1, syncDao.findRoutineSlots("rout-dup").size());
        assertEquals("Dia A", syncDao.findRoutineSlots("rout-dup").get(0).label);
        List<BodyMetricValueEntity> bmValues = syncDao.findBodyMetricValues("bm-dup");
        assertEquals(1, bmValues.size());
        assertEquals(80_000.0, bmValues.get(0).value, 0.001);
        assertNotNull(syncDao.findRoutineAny("rout-dup", userId));
    }

    @Test
    public void preventsCrossAccountForeignKeyContaminationWhenRestoringIntoSecondUser() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userA = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        seedRichUser(container, syncDao, userA);

        // Create and activate a second local account while userA's rows remain in SQLite.
        String userB = "user-second";
        createUserAndSelect(container, userB);

        AchievementDefinitionEntity def = container.database.achievementDao().findActiveDefinitions().get(0);
        int tierLevel = 1;
        for (AchievementTierEntity tier : container.database.achievementDao().findAllTiers()) {
            if (def.id.equals(tier.definitionId)) {
                tierLevel = tier.level;
                break;
            }
        }

        UserDataExport incomingForB = new UserDataExport(
                UserDataExport.SCHEMA_VERSION,
                4000L,
                "2026-09-21",
                WeightUnit.KILOGRAM,
                null,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.singletonList(new ExportedTemplate(
                        "tpl-b",
                        "Treino B",
                        null,
                        null,
                        TemplateOrigin.CREATED,
                        null,
                        3000L,
                        3000L,
                        Collections.emptyList(),
                        Collections.singletonList(new ExportedTemplateExercise(
                                0, "ex-rich", "Rosca de A", null, 60, null,
                                SideMode.COMBINED, null, Collections.emptyList())))),
                Collections.singletonList(new ExportedSession(
                        "sess-b",
                        "tpl-rich",
                        "Sessão B",
                        "2026-09-21",
                        "America/Sao_Paulo",
                        3000L,
                        4000L,
                        0L,
                        5,
                        null,
                        "rout-rich",
                        "2026-09-21",
                        Collections.emptyList(),
                        Collections.singletonList(new ExportedSessionExercise(
                                0,
                                "ex-rich",
                                "Rosca de A",
                                null,
                                TrackingType.WEIGHT_REPS,
                                LoadBasis.TOTAL,
                                1,
                                Laterality.BILATERAL,
                                SideMode.COMBINED,
                                90,
                                null,
                                null,
                                null,
                                Collections.emptyList())))),
                Collections.emptyList(),
                Collections.singletonList(new ExportedPersonalRecord(
                        "pr-cross",
                        container.database.exerciseDao().findSystemExercisesWithCode().get(0).id,
                        "Supino",
                        PersonalRecordType.MAX_WEIGHT,
                        100_000L,
                        100_000L,
                        5,
                        LoadBasis.TOTAL,
                        "sess-rich",
                        4000L,
                        true)),
                Arrays.asList(
                        new ExportedRoutine(
                                "rout-b",
                                "Rotina B",
                                RoutineKind.CYCLE,
                                "2026-09-21",
                                false,
                                false,
                                "07:00",
                                15,
                                Collections.singletonList(new ExportedRoutineSlot(0, "tpl-rich", "Dia A")),
                                Collections.emptyList()),
                        new ExportedRoutine(
                                "rout-rich",
                                "Rotina de A",
                                RoutineKind.CYCLE,
                                "2026-09-21",
                                false,
                                false,
                                "07:00",
                                15,
                                Collections.emptyList(),
                                Collections.singletonList(new ExportedRoutineAdjustment(
                                        "adj-cross",
                                        RoutineAdjustment.Kind.SKIP,
                                        "2026-09-22",
                                        0,
                                        null,
                                        null,
                                        4000L)))),
                Collections.emptyList(),
                Collections.singletonList(new ExportedAchievement(
                        def.code, def.name, tierLevel, "Bronze", 4000L, "sess-rich")));

        BackupImportReport report = container.export.importBackupSync(incomingForB);

        assertEquals(1, report.templatesImported());
        assertEquals(1, report.sessionsImported());
        assertEquals(1, report.routinesImported());
        assertEquals(0, report.personalRecordsImported());
        assertEquals(1, report.achievementsImported());
        // Cross-account refs rejected: template exercise (1) + session exercise (1) + PR (1) + adj-cross (1) = 4
        assertEquals(4, report.skippedUnresolved());
        assertEquals(1, report.skippedExisting()); // rout-rich itself already belongs to userA

        assertTrue(syncDao.findTemplateExercises("tpl-b").isEmpty());
        WorkoutSessionEntity importedSession = syncDao.findSessionAny("sess-b", userB);
        assertNotNull(importedSession);
        assertNull(importedSession.templateId);
        assertNull(importedSession.routineId);
        assertTrue(syncDao.findSessionExercises("sess-b").isEmpty());

        List<RoutineSlotEntity> bSlots = syncDao.findRoutineSlots("rout-b");
        assertEquals(1, bSlots.size());
        assertNull(bSlots.get(0).templateId);

        assertNull("Routine adjustments must never be injected into another user's routine",
                syncDao.findRoutineAdjustmentById("adj-cross"));
        assertFalse(syncDao.personalRecordExists("pr-cross"));

        List<UserAchievementEntity> bAchievements = container.database.achievementDao().findUnlockedForUser(userB);
        assertEquals(1, bAchievements.size());
        assertNull(bAchievements.get(0).sessionId);
    }

    @Test
    public void rejectsCrossScopeForeignAndInactiveTechniquesAndReportsUnresolvedAndKeepsPrimaryEquipment() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userA = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        // Seed a foreign-user active SET technique and a retired system SET technique.
        container.database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO training_technique (id, owner_user_id, code, name, scope,"
                        + " counts_as_working_set, sort_order, is_active, created_at, updated_at)"
                        + " VALUES ('tech-foreign', '" + userA + "', 'FORN', 'Técnica de A', 'SET',"
                        + " 1, 90, 1, 100, 100)");
        container.database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO training_technique (id, owner_user_id, code, name, scope,"
                        + " counts_as_working_set, sort_order, is_active, created_at, updated_at)"
                        + " VALUES ('tech-retired', NULL, 'RETIRED_SET', 'Técnica Inativa', 'SET',"
                        + " 1, 91, 0, 100, 100)");

        String userB = "user-technique-check";
        createUserAndSelect(container, userB);

        String validMuscleCode = container.database.catalogDao().findAllMuscles().get(0).code;
        String validEquipCode = container.database.catalogDao().findAllEquipment().get(0).code;
        String sysExId = container.database.exerciseDao().findSystemExercisesWithCode().get(0).id;

        UserDataExport incoming = new UserDataExport(
                UserDataExport.SCHEMA_VERSION,
                5000L,
                "2026-09-21",
                WeightUnit.KILOGRAM,
                null,
                Collections.emptyList(),
                Collections.singletonList(new ExportedExercise(
                        "ex-equip-fallback",
                        "Exercício Equipamento",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        TrackingType.WEIGHT_REPS,
                        LoadBasis.TOTAL,
                        1,
                        Laterality.BILATERAL,
                        Collections.singletonList(validMuscleCode),
                        Collections.emptyList(),
                        Arrays.asList("UNKNOWN_EQUIP", validEquipCode),
                        5000L,
                        5000L)),
                Collections.singletonList(new ExportedTemplate(
                        "tpl-scope",
                        "Treino Escopo",
                        null,
                        null,
                        TemplateOrigin.CREATED,
                        null,
                        5000L,
                        5000L,
                        Collections.singletonList(new ExportedTemplateGroup(
                                "tg-bad", "A", "AQ", 90, 0)),
                        Collections.singletonList(new ExportedTemplateExercise(
                                0,
                                sysExId,
                                "Supino",
                                "tg-bad",
                                90,
                                null,
                                SideMode.COMBINED,
                                "SS",
                                Arrays.asList(
                                        new ExportedTemplateSet(0, 8, 10, 50_000L, null, 90, "SS"),
                                        new ExportedTemplateSet(1, 8, 10, 50_000L, null, 90, "FORN"),
                                        new ExportedTemplateSet(2, 8, 10, 50_000L, null, 90, "RETIRED_SET"),
                                        new ExportedTemplateSet(3, 8, 10, 50_000L, null, 90, "AQ")))))),
                Collections.singletonList(new ExportedSession(
                        "sess-scope",
                        null,
                        "Sessão Escopo",
                        "2026-09-21",
                        "America/Sao_Paulo",
                        4000L,
                        5000L,
                        0L,
                        5,
                        null,
                        null,
                        null,
                        Arrays.asList(
                                new ExportedSessionGroup("sg-bad", "A", "AQ", 90, 0),
                                new ExportedSessionGroup("sg-ok", "B", "SS", 90, 1)),
                        Collections.singletonList(new ExportedSessionExercise(
                                0,
                                sysExId,
                                "Supino",
                                "sg-bad",
                                TrackingType.WEIGHT_REPS,
                                LoadBasis.TOTAL,
                                1,
                                Laterality.BILATERAL,
                                SideMode.COMBINED,
                                90,
                                null,
                                null,
                                "AQ",
                                Collections.singletonList(new ExportedSetLog(
                                        1, 0, "FORN", false, 8, 10, 50_000L, null, 90,
                                        50_000L, 10, null, null, null, SetStatus.COMPLETED, 4500L, null)))))),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList());

        BackupImportReport report = container.export.importBackupSync(incoming);

        assertEquals(1, report.customExercisesImported());
        assertEquals(1, report.templatesImported());
        assertEquals(1, report.sessionsImported());
        // Unresolved: 1 unknown equipment + 5 template techniques (group AQ, ex SS, set SS, FORN, RETIRED_SET)
        // + 3 session techniques (group AQ, ex AQ, set FORN) = 9.
        assertEquals(9, report.skippedUnresolved());

        List<ExerciseEquipmentEntity> exEquipment = syncDao.findExerciseEquipment("ex-equip-fallback");
        assertEquals(1, exEquipment.size());
        assertTrue("First valid equipment after an unresolved code must stay primary",
                exEquipment.get(0).isPrimary);

        List<TemplateExerciseGroupEntity> tplGroups = syncDao.findTemplateGroups("tpl-scope");
        assertEquals(1, tplGroups.size());
        assertNull(tplGroups.get(0).techniqueId);

        List<TemplateExerciseEntity> tplExercises = syncDao.findTemplateExercises("tpl-scope");
        assertEquals(1, tplExercises.size());
        assertNull(tplExercises.get(0).techniqueId);

        List<TemplateSetEntity> tplSets = syncDao.findTemplateSets("tpl-scope");
        assertEquals(4, tplSets.size());
        assertNull(tplSets.get(0).techniqueId);
        assertNull(tplSets.get(1).techniqueId);
        assertNull(tplSets.get(2).techniqueId);
        assertNotNull(tplSets.get(3).techniqueId);

        List<SessionExerciseGroupEntity> sessGroups = syncDao.findSessionGroups("sess-scope");
        assertEquals(2, sessGroups.size());
        assertNull(sessGroups.get(0).techniqueId);
        assertNull("Snapshot group techniqueCode must clear when GROUP scope lookup fails",
                sessGroups.get(0).techniqueCode);
        assertNotNull(sessGroups.get(1).techniqueId);
        assertEquals("SS", sessGroups.get(1).techniqueCode);

        List<SessionExerciseEntity> sessExercises = syncDao.findSessionExercises("sess-scope");
        assertEquals(1, sessExercises.size());
        assertNull(sessExercises.get(0).techniqueId);

        List<SetLogEntity> sessSets = syncDao.findSessionSets("sess-scope");
        assertEquals(1, sessSets.size());
        assertNull(sessSets.get(0).techniqueId);
    }

    private static void createUserAndSelect(AppContainer container, String userId) {
        UserProfileEntity profile = new UserProfileEntity();
        profile.id = userId;
        profile.isLocal = true;
        profile.displayName = "Restaurado";
        profile.createdAt = 10L;
        profile.updatedAt = 10L;
        container.database.userProfileDao().insert(profile);
        container.database.metadataDao().put(new AppMetadataEntity(
                AppMetadataEntity.KEY_CURRENT_USER_ID, userId));
    }

    private static void seedRichUser(AppContainer container, SyncDao syncDao, String userId) {
        syncDao.upsertUserSetting(new UserSettingEntity(
                userId, UserSettingEntity.KEY_WEIGHT_UNIT, WeightUnit.POUND.name(), 100L));

        ExerciseEntity custom = new ExerciseEntity();
        custom.id = "ex-rich";
        custom.ownerUserId = userId;
        custom.name = "Rosca Autoral";
        custom.searchText = "rosca autoral";
        custom.trackingType = TrackingType.WEIGHT_REPS;
        custom.loadBasis = LoadBasis.PER_IMPLEMENT;
        custom.implementCount = 2;
        custom.laterality = Laterality.UNILATERAL;
        custom.isActive = true;
        custom.createdAt = 100L;
        custom.updatedAt = 100L;
        custom.syncStatus = SyncStatus.PENDING;
        syncDao.insertExercise(custom);

        String muscleId = container.database.catalogDao().findAllMuscles().get(0).id;
        String equipId = container.database.catalogDao().findAllEquipment().get(0).id;
        ExerciseMuscleEntity em = new ExerciseMuscleEntity();
        em.exerciseId = custom.id;
        em.muscleId = muscleId;
        em.role = MuscleRole.PRIMARY;
        em.sortOrder = 0;
        syncDao.insertExerciseMuscles(Collections.singletonList(em));

        ExerciseEquipmentEntity ee = new ExerciseEquipmentEntity();
        ee.exerciseId = custom.id;
        ee.equipmentId = equipId;
        ee.isPrimary = true;
        syncDao.insertExerciseEquipment(Collections.singletonList(ee));

        WorkoutTemplateEntity tpl = new WorkoutTemplateEntity();
        tpl.id = "tpl-rich";
        tpl.ownerUserId = userId;
        tpl.name = "Upper Rich";
        tpl.origin = TemplateOrigin.CREATED;
        tpl.createdAt = 100L;
        tpl.updatedAt = 100L;
        tpl.syncStatus = SyncStatus.PENDING;
        syncDao.insertTemplate(tpl);

        TemplateExerciseGroupEntity tg = new TemplateExerciseGroupEntity();
        tg.id = "tg-rich";
        tg.templateId = tpl.id;
        tg.label = "A";
        tg.restAfterRoundSeconds = 90;
        tg.position = 0;
        syncDao.insertTemplateGroups(Collections.singletonList(tg));

        TemplateExerciseEntity te = new TemplateExerciseEntity();
        te.id = "te-rich";
        te.templateId = tpl.id;
        te.exerciseId = custom.id;
        te.groupId = tg.id;
        te.position = 0;
        te.restSeconds = 90;
        te.sideMode = SideMode.PER_SIDE;
        syncDao.insertTemplateExercises(Collections.singletonList(te));

        TemplateSetEntity ts = new TemplateSetEntity();
        ts.id = "ts-rich";
        ts.templateExerciseId = te.id;
        ts.position = 0;
        ts.targetRepsMin = 8;
        ts.targetRepsMax = 10;
        syncDao.insertTemplateSets(Collections.singletonList(ts));

        RoutineEntity r = new RoutineEntity();
        r.id = "rout-rich";
        r.ownerUserId = userId;
        r.name = "Ciclo Rich";
        r.kind = RoutineKind.CYCLE;
        r.anchorDate = "2026-09-21";
        r.isActive = true;
        r.createdAt = 100L;
        r.updatedAt = 100L;
        r.syncStatus = SyncStatus.PENDING;
        syncDao.insertRoutine(r);

        RoutineSlotEntity slot = new RoutineSlotEntity();
        slot.id = "rs-rich";
        slot.routineId = r.id;
        slot.dayIndex = 0;
        slot.templateId = tpl.id;
        slot.label = "Upper";
        syncDao.insertRoutineSlots(Collections.singletonList(slot));

        WorkoutSessionEntity s = new WorkoutSessionEntity();
        s.id = "sess-rich";
        s.ownerUserId = userId;
        s.templateId = tpl.id;
        s.routineId = r.id;
        s.routineDate = "2026-09-21";
        s.name = "Upper Rich";
        s.status = SessionStatus.COMPLETED;
        s.startedAt = 1000L;
        s.endedAt = 3000L;
        s.timeZone = "America/Sao_Paulo";
        s.localDate = "2026-09-21";
        s.createdAt = 1000L;
        s.updatedAt = 3000L;
        s.syncStatus = SyncStatus.PENDING;
        syncDao.insertSession(s);

        SessionExerciseGroupEntity sg = new SessionExerciseGroupEntity();
        sg.id = "sg-rich";
        sg.sessionId = s.id;
        sg.label = "A";
        sg.restAfterRoundSeconds = 90;
        sg.position = 0;
        syncDao.insertSessionGroups(Collections.singletonList(sg));

        SessionExerciseEntity se = new SessionExerciseEntity();
        se.id = "se-rich";
        se.sessionId = s.id;
        se.exerciseId = custom.id;
        se.groupId = sg.id;
        se.position = 0;
        se.exerciseName = custom.name;
        se.trackingType = TrackingType.WEIGHT_REPS;
        se.loadBasis = LoadBasis.PER_IMPLEMENT;
        se.implementCount = 2;
        se.laterality = Laterality.UNILATERAL;
        se.sideMode = SideMode.PER_SIDE;
        se.restSeconds = 90;
        syncDao.insertSessionExercises(Collections.singletonList(se));

        SetLogEntity slParent = new SetLogEntity();
        slParent.id = "sl-rich-1";
        slParent.sessionExerciseId = se.id;
        slParent.position = 0;
        slParent.plannedRestSeconds = 90;
        slParent.weightGrams = 22_000L;
        slParent.repsLeft = 10;
        slParent.repsRight = 10;
        slParent.status = SetStatus.COMPLETED;
        slParent.completedAt = 2000L;

        SetLogEntity slDrop = new SetLogEntity();
        slDrop.id = "sl-rich-2";
        slDrop.sessionExerciseId = se.id;
        slDrop.parentSetId = slParent.id;
        slDrop.position = 0;
        slDrop.plannedRestSeconds = 0;
        slDrop.weightGrams = 16_000L;
        slDrop.repsLeft = 8;
        slDrop.repsRight = 8;
        slDrop.status = SetStatus.COMPLETED;
        slDrop.completedAt = 2100L;
        syncDao.insertSetLogs(Arrays.asList(slParent, slDrop));

        RoutineAdjustmentEntity adj = new RoutineAdjustmentEntity();
        adj.id = "adj-rich";
        adj.routineId = r.id;
        adj.kind = RoutineAdjustment.Kind.SUBSTITUTE;
        adj.effectiveDate = "2026-09-21";
        adj.templateId = tpl.id;
        adj.sessionId = s.id;
        adj.createdAt = 1500L;
        syncDao.insertRoutineAdjustmentIfAbsent(adj);

        container.bodyMeasurements.ensureDefinitions();
        BodyMeasurementEntity bm = new BodyMeasurementEntity();
        bm.id = "bm-rich";
        bm.ownerUserId = userId;
        bm.measuredAt = 5000L;
        bm.localDate = "2026-09-21";
        bm.source = "MANUAL";
        bm.createdAt = 5000L;
        bm.updatedAt = 5000L;
        bm.syncStatus = SyncStatus.PENDING;
        syncDao.insertBodyMeasurement(bm);

        BodyMetricValueEntity wVal = new BodyMetricValueEntity();
        wVal.id = "bmv-w";
        wVal.measurementId = bm.id;
        wVal.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
        wVal.value = 80_500.0;
        BodyMetricValueEntity bfVal = new BodyMetricValueEntity();
        bfVal.id = "bmv-bf";
        bfVal.measurementId = bm.id;
        bfVal.metricId = BodyMetricDefinitionEntity.idFor(BioimpedanceMetric.BODY_FAT_PERCENT);
        bfVal.value = 14.5;
        syncDao.insertBodyMetricValues(Arrays.asList(wVal, bfVal));

        GoalEntity goal = new GoalEntity();
        goal.id = "goal-rich";
        goal.ownerUserId = userId;
        goal.kind = GoalKind.SESSIONS_PER_WEEK;
        goal.target = 4;
        goal.startsOn = "2026-09-21";
        goal.isActive = true;
        goal.createdAt = 100L;
        goal.updatedAt = 100L;
        goal.syncStatus = SyncStatus.PENDING;
        syncDao.insertGoal(goal);

        PersonalRecordEntity pr = new PersonalRecordEntity();
        pr.id = "pr-rich";
        pr.ownerUserId = userId;
        pr.exerciseId = custom.id;
        pr.recordType = PersonalRecordType.MAX_WEIGHT;
        pr.value = 22_000L;
        pr.reps = 10;
        pr.loadBasis = LoadBasis.PER_IMPLEMENT;
        pr.sessionId = s.id;
        pr.achievedAt = 2000L;
        pr.isBaseline = true;
        syncDao.insertPersonalRecordIfAbsent(pr);

        String defId = container.database.achievementDao().findActiveDefinitions().get(0).id;
        String tierId = container.database.achievementDao().findAllTiers().get(0).id;
        UserAchievementEntity ua = new UserAchievementEntity();
        ua.id = "ua-rich";
        ua.ownerUserId = userId;
        ua.definitionId = defId;
        ua.tierId = tierId;
        ua.unlockedAt = 3100L;
        ua.sessionId = s.id;
        syncDao.insertUserAchievementIfAbsent(ua);
    }
}
