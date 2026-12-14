package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.AchievementDao;
import io.github.thiagojosetj.gym.data.local.dao.BodyMeasurementDao;
import io.github.thiagojosetj.gym.data.local.dao.CatalogDao;
import io.github.thiagojosetj.gym.data.local.dao.ExerciseDao;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.EquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.MuscleEntity;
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
import io.github.thiagojosetj.gym.data.local.entity.TrainingTechniqueEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.domain.export.BackupImportReport;
import io.github.thiagojosetj.gym.domain.export.BackupParseException;
import io.github.thiagojosetj.gym.domain.export.BodyMeasurementCsvExporter;
import io.github.thiagojosetj.gym.domain.export.ExportFilename;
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
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSetting;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplate;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplateExercise;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplateGroup;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedTemplateSet;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.Summary;
import io.github.thiagojosetj.gym.domain.export.UserDataJsonExporter;
import io.github.thiagojosetj.gym.domain.export.UserDataJsonParser;
import io.github.thiagojosetj.gym.domain.export.WorkoutHistoryCsvExporter;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.domain.technique.TechniqueScope;
import io.github.thiagojosetj.gym.domain.util.Ids;
import io.github.thiagojosetj.gym.domain.util.TextNormalizer;
import io.github.thiagojosetj.gym.ui.common.Today;

/**
 * Offline-first repository exporting and restoring a consistent, user-scoped snapshot of local
 * training data in human-readable JSON and RFC 4180 CSV (ADR-0050, ADR-0051).
 */
public final class ExportRepository {

    @FunctionalInterface
    public interface OutputStreamOpener {
        @Nullable
        OutputStream open() throws IOException;
    }

    @FunctionalInterface
    public interface InputStreamOpener {
        @Nullable
        InputStream open() throws IOException;
    }

    private final AppDatabase database;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;
    private final Supplier<ZoneId> zone;

    public ExportRepository(
            AppDatabase database,
            UserRepository users,
            AppExecutors executors,
            Clock clock,
            Supplier<ZoneId> zone) {
        this.database = database;
        this.users = users;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
    }

    public String suggestedJsonFilename() {
        return ExportFilename.jsonBackup(Today.of(clock, zone.get()));
    }

    public String suggestedCsvFilename() {
        return ExportFilename.csvHistory(Today.of(clock, zone.get()));
    }

    public String suggestedBodyCsvFilename() {
        return ExportFilename.csvBodyMeasurements(Today.of(clock, zone.get()));
    }

    public void exportJson(
            OutputStreamOpener opener,
            Consumer<Summary> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            UserDataExport snapshot = buildExportSync();
            String json = UserDataJsonExporter.toJson(snapshot);
            writeUtf8(opener, json);
            return snapshot.summary();
        }, onSuccess, onError);
    }

    public void exportCsv(
            OutputStreamOpener opener,
            Consumer<Summary> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            UserDataExport snapshot = buildExportSync();
            String csv = WorkoutHistoryCsvExporter.toCsv(
                    snapshot.completedSessions(), snapshot.displayWeightUnit());
            writeUtf8(opener, csv);
            return snapshot.summary();
        }, onSuccess, onError);
    }

    public void exportBodyMeasurementsCsv(
            OutputStreamOpener opener,
            Consumer<Summary> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            UserDataExport snapshot = buildExportSync();
            String csv = BodyMeasurementCsvExporter.toCsv(
                    snapshot.bodyMeasurements(), snapshot.displayWeightUnit());
            writeUtf8(opener, csv);
            return snapshot.summary();
        }, onSuccess, onError);
    }

    public void inspectJsonBackup(
            InputStreamOpener opener,
            Consumer<UserDataExport> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            String rawJson = readUtf8Bounded(opener, UserDataJsonParser.MAX_JSON_BYTES);
            return UserDataJsonParser.parse(rawJson);
        }, onSuccess, onError);
    }

    public void importJsonBackup(
            UserDataExport backup,
            Consumer<BackupImportReport> onSuccess,
            Consumer<Throwable> onError) {
        executors.runOnDisk(() -> importBackupSync(backup), onSuccess, onError);
    }

    /**
     * Restores a validated backup snapshot into the active local account inside one transaction,
     * preserving all existing local rows with matching IDs (non-destructive merge, ADR-0051).
     */
    public BackupImportReport importBackupSync(UserDataExport backup) {
        if (backup == null) {
            throw new IllegalArgumentException("backup must not be null");
        }
        return database.runInTransaction(() -> {
            String userId = users.ensureCurrentUser();
            long now = clock.millis();
            SyncDao syncDao = database.syncDao();
            CatalogDao catalogDao = database.catalogDao();
            BodyMeasurementDao bodyDao = database.bodyMeasurementDao();
            AchievementDao achievementDao = database.achievementDao();

            Map<String, String> muscleIdByCode = indexMuscles(catalogDao);
            Map<String, String> equipmentIdByCode = indexEquipment(catalogDao);
            Map<TechniqueScope, Map<String, String>> techniquesByScope = indexTechniques(catalogDao, userId);
            Map<String, String> metricIdByCode = indexMetrics(bodyDao);

            ImportCounters counts = new ImportCounters();
            importCustomExercises(syncDao, userId, now, backup.customExercises(),
                    muscleIdByCode, equipmentIdByCode, counts);
            importTemplates(syncDao, userId, now, backup.templates(), techniquesByScope, counts);
            importRoutines(syncDao, userId, now, backup.routines(), counts);
            importCompletedSessions(syncDao, userId, now, backup.completedSessions(),
                    techniquesByScope, counts);
            importRoutineAdjustments(syncDao, userId, backup.routines(), counts);
            importBodyMeasurements(syncDao, userId, now, backup.bodyMeasurements(),
                    metricIdByCode, counts);
            importGoals(syncDao, userId, now, backup.goals(), counts);
            importPersonalRecords(syncDao, userId, backup.personalRecords(), counts);
            importAchievements(syncDao, achievementDao, userId, backup.achievements(), counts);
            importSettings(syncDao, userId, backup.settings(), counts);
            return counts.toReport();
        });
    }

    /**
     * Reads every user-owned table inside a single database transaction so the exported backup is
     * point-in-time consistent across sections.
     */
    public UserDataExport buildExportSync() {
        return database.runInTransaction(() -> {
            String userId = users.ensureCurrentUser();
            SyncDao syncDao = database.syncDao();
            ExerciseDao exerciseDao = database.exerciseDao();
            BodyMeasurementDao bodyDao = database.bodyMeasurementDao();
            AchievementDao achievementDao = database.achievementDao();

            UserProfileEntity profile = database.userProfileDao().findById(userId);
            String displayName = profile == null ? null : profile.displayName;

            List<UserSettingEntity> rawSettings = syncDao.findAllUserSettings(userId);
            AppSettings parsedSettings = SettingsRepository.toSettings(rawSettings);
            WeightUnit displayWeightUnit = parsedSettings.weightUnit();

            Map<String, TrainingTechniqueEntity> techniquesById = new HashMap<>();
            for (TrainingTechniqueEntity t : database.techniqueDao().findVisible()) {
                techniquesById.put(t.id, t);
            }

            Map<String, String> exerciseNames = new HashMap<>();
            List<ExportedExercise> customExercises = exportCustomExercises(
                    syncDao, exerciseDao, userId, exerciseNames);

            List<ExportedSetting> settings = new ArrayList<>(rawSettings.size());
            for (UserSettingEntity s : rawSettings) {
                settings.add(new ExportedSetting(s.key, s.value, s.updatedAt));
            }
            settings.sort(Comparator.comparing(ExportedSetting::key));

            List<ExportedTemplate> templates = exportTemplates(
                    syncDao, exerciseDao, userId, techniquesById, exerciseNames);

            List<ExportedSession> sessions = exportCompletedSessions(
                    syncDao, userId, techniquesById);

            List<ExportedBodyMeasurement> bodyMeasurements = exportBodyMeasurements(
                    syncDao, bodyDao, userId);

            List<ExportedPersonalRecord> personalRecords = exportPersonalRecords(
                    syncDao, exerciseDao, userId, exerciseNames);

            List<ExportedRoutine> routines = exportRoutines(syncDao, userId);
            List<ExportedGoal> goals = exportGoals(syncDao, userId);
            List<ExportedAchievement> achievements = exportAchievements(
                    syncDao, achievementDao, userId);

            LocalDate today = Today.of(clock, zone.get());
            return new UserDataExport(
                    UserDataExport.SCHEMA_VERSION,
                    clock.millis(),
                    today.toString(),
                    displayWeightUnit,
                    displayName,
                    settings,
                    customExercises,
                    templates,
                    sessions,
                    bodyMeasurements,
                    personalRecords,
                    routines,
                    goals,
                    achievements);
        });
    }

    private static List<ExportedExercise> exportCustomExercises(
            SyncDao syncDao,
            ExerciseDao exerciseDao,
            String userId,
            Map<String, String> exerciseNames) {
        List<ExerciseEntity> allCustom = syncDao.findAllCustomExercises(userId);
        List<ExportedExercise> result = new ArrayList<>();
        for (ExerciseEntity e : allCustom) {
            exerciseNames.put(e.id, e.name);
            if (e.deletedAt != null || !e.isActive) {
                continue;
            }
            result.add(new ExportedExercise(
                    e.id,
                    e.name,
                    e.aliases,
                    e.description,
                    e.instructions,
                    e.tips,
                    e.commonMistakes,
                    e.notes,
                    e.trackingType,
                    e.loadBasis,
                    e.implementCount,
                    e.laterality,
                    exerciseDao.findMuscleCodes(e.id, MuscleRole.PRIMARY),
                    exerciseDao.findMuscleCodes(e.id, MuscleRole.SECONDARY),
                    exerciseDao.findEquipmentCodes(e.id),
                    e.createdAt,
                    e.updatedAt));
        }
        result.sort(Comparator.comparing(ExportedExercise::name)
                .thenComparing(ExportedExercise::id));
        return result;
    }

    private static List<ExportedTemplate> exportTemplates(
            SyncDao syncDao,
            ExerciseDao exerciseDao,
            String userId,
            Map<String, TrainingTechniqueEntity> techniquesById,
            Map<String, String> exerciseNames) {
        List<WorkoutTemplateEntity> allTemplates = syncDao.findAllTemplates(userId);
        List<ExportedTemplate> result = new ArrayList<>();
        for (WorkoutTemplateEntity t : allTemplates) {
            if (t.deletedAt != null) {
                continue;
            }
            List<TemplateExerciseGroupEntity> rawGroups = syncDao.findTemplateGroups(t.id);
            List<ExportedTemplateGroup> groups = new ArrayList<>(rawGroups.size());
            for (TemplateExerciseGroupEntity g : rawGroups) {
                groups.add(new ExportedTemplateGroup(
                        g.id, g.label, techniqueCode(techniquesById, g.techniqueId),
                        g.restAfterRoundSeconds, g.position));
            }

            List<TemplateExerciseEntity> rawExercises = syncDao.findTemplateExercises(t.id);
            List<TemplateSetEntity> rawSets = syncDao.findTemplateSets(t.id);
            Map<String, List<ExportedTemplateSet>> setsByExercise = new HashMap<>();
            for (TemplateSetEntity ts : rawSets) {
                setsByExercise
                        .computeIfAbsent(ts.templateExerciseId, k -> new ArrayList<>())
                        .add(new ExportedTemplateSet(
                                ts.position,
                                ts.targetRepsMin,
                                ts.targetRepsMax,
                                ts.targetWeightGrams,
                                ts.targetDurationSeconds,
                                ts.restSeconds,
                                techniqueCode(techniquesById, ts.techniqueId)));
            }

            List<ExportedTemplateExercise> exercises = new ArrayList<>(rawExercises.size());
            for (TemplateExerciseEntity te : rawExercises) {
                String exName = resolveExerciseName(syncDao, exerciseDao, exerciseNames, te.exerciseId);
                List<ExportedTemplateSet> sets = setsByExercise.getOrDefault(
                        te.id, Collections.emptyList());
                exercises.add(new ExportedTemplateExercise(
                        te.position,
                        te.exerciseId,
                        exName,
                        te.groupId,
                        te.restSeconds,
                        te.notes,
                        te.sideMode,
                        techniqueCode(techniquesById, te.techniqueId),
                        sets));
            }

            result.add(new ExportedTemplate(
                    t.id, t.name, t.description, t.notes, t.origin, t.archivedAt,
                    t.createdAt, t.updatedAt, groups, exercises));
        }
        result.sort(Comparator.comparingLong(ExportedTemplate::createdAtMs)
                .thenComparing(ExportedTemplate::id));
        return result;
    }

    private static List<ExportedSession> exportCompletedSessions(
            SyncDao syncDao,
            String userId,
            Map<String, TrainingTechniqueEntity> techniquesById) {
        List<WorkoutSessionEntity> allSessions = syncDao.findAllFinishedSessions(userId);
        List<WorkoutSessionEntity> completed = new ArrayList<>();
        for (WorkoutSessionEntity s : allSessions) {
            if (s.deletedAt == null && s.status == SessionStatus.COMPLETED) {
                completed.add(s);
            }
        }
        completed.sort(Comparator.comparing((WorkoutSessionEntity s) -> s.localDate)
                .thenComparingLong(s -> s.startedAt)
                .thenComparing(s -> s.id));

        List<ExportedSession> result = new ArrayList<>(completed.size());
        for (WorkoutSessionEntity s : completed) {
            List<SessionExerciseGroupEntity> rawGroups = syncDao.findSessionGroups(s.id);
            List<ExportedSessionGroup> groups = new ArrayList<>(rawGroups.size());
            for (SessionExerciseGroupEntity g : rawGroups) {
                String code = g.techniqueCode != null
                        ? g.techniqueCode
                        : techniqueCode(techniquesById, g.techniqueId);
                groups.add(new ExportedSessionGroup(
                        g.id, g.label, code, g.restAfterRoundSeconds, g.position));
            }

            List<SessionExerciseEntity> rawExercises = syncDao.findSessionExercises(s.id);
            List<SetLogEntity> rawSets = syncDao.findSessionSets(s.id);

            Map<String, List<SetLogEntity>> parentsByEx = new HashMap<>();
            Map<String, List<SetLogEntity>> childrenByParent = new HashMap<>();
            for (SetLogEntity sl : rawSets) {
                if (sl.parentSetId == null) {
                    parentsByEx.computeIfAbsent(sl.sessionExerciseId, k -> new ArrayList<>()).add(sl);
                } else {
                    childrenByParent.computeIfAbsent(sl.parentSetId, k -> new ArrayList<>()).add(sl);
                }
            }

            List<ExportedSessionExercise> exercises = new ArrayList<>(rawExercises.size());
            for (SessionExerciseEntity se : rawExercises) {
                List<SetLogEntity> parents = parentsByEx.getOrDefault(se.id, Collections.emptyList());
                List<ExportedSetLog> exportedSets = new ArrayList<>();
                int setNum = 1;
                for (SetLogEntity parent : parents) {
                    exportedSets.add(toExportedSet(parent, setNum, 0, techniquesById));
                    List<SetLogEntity> drops = childrenByParent.getOrDefault(
                            parent.id, Collections.emptyList());
                    for (int d = 0; d < drops.size(); d++) {
                        exportedSets.add(toExportedSet(drops.get(d), setNum, d + 1, techniquesById));
                    }
                    setNum++;
                }

                exercises.add(new ExportedSessionExercise(
                        se.position,
                        se.exerciseId,
                        se.exerciseName,
                        se.groupId,
                        se.trackingType,
                        se.loadBasis,
                        se.implementCount,
                        se.laterality,
                        se.sideMode,
                        se.restSeconds,
                        se.permanentNotes,
                        se.notes,
                        techniqueCode(techniquesById, se.techniqueId),
                        exportedSets));
            }

            result.add(new ExportedSession(
                    s.id, s.templateId, s.name, s.localDate, s.timeZone,
                    s.startedAt, s.endedAt, s.totalPausedMs, s.rating, s.notes,
                    s.routineId, s.routineDate, groups, exercises));
        }
        return result;
    }

    private static ExportedSetLog toExportedSet(
            SetLogEntity sl,
            int setNumber,
            int dropStage,
            Map<String, TrainingTechniqueEntity> techniquesById) {
        TrainingTechniqueEntity tech = sl.techniqueId == null
                ? null : techniquesById.get(sl.techniqueId);
        String code = tech == null ? null : tech.code;
        boolean warmup = tech != null && !tech.countsAsWorkingSet;
        return new ExportedSetLog(
                setNumber,
                dropStage,
                code,
                warmup,
                sl.plannedRepsMin,
                sl.plannedRepsMax,
                sl.plannedWeightGrams,
                sl.plannedDurationSeconds,
                sl.plannedRestSeconds,
                sl.weightGrams,
                sl.reps,
                sl.repsLeft,
                sl.repsRight,
                sl.durationSeconds,
                sl.status,
                sl.completedAt,
                sl.notes);
    }

    private static List<ExportedBodyMeasurement> exportBodyMeasurements(
            SyncDao syncDao, BodyMeasurementDao bodyDao, String userId) {
        Map<String, BodyMetricDefinitionEntity> defsById = new HashMap<>();
        for (BodyMetricDefinitionEntity def : bodyDao.findAllDefinitions()) {
            defsById.put(def.id, def);
        }

        List<BodyMeasurementEntity> all = syncDao.findAllBodyMeasurements(userId);
        List<BodyMeasurementEntity> active = new ArrayList<>();
        for (BodyMeasurementEntity m : all) {
            if (m.deletedAt == null) {
                active.add(m);
            }
        }
        active.sort(Comparator.comparing((BodyMeasurementEntity m) -> m.localDate)
                .thenComparingLong(m -> m.measuredAt)
                .thenComparing(m -> m.id));

        List<ExportedBodyMeasurement> result = new ArrayList<>(active.size());
        for (BodyMeasurementEntity m : active) {
            List<BodyMetricValueEntity> rawValues = syncDao.findBodyMetricValues(m.id);
            List<ExportedBodyMetricValue> values = new ArrayList<>(rawValues.size());
            for (BodyMetricValueEntity v : rawValues) {
                BodyMetricDefinitionEntity def = defsById.get(v.metricId);
                values.add(new ExportedBodyMetricValue(
                        def != null ? def.code : v.metricId,
                        def != null ? def.name : v.metricId,
                        def != null ? def.unit : "",
                        v.value));
            }
            values.sort(Comparator.comparing(ExportedBodyMetricValue::metricCode));
            result.add(new ExportedBodyMeasurement(
                    m.id, m.localDate, m.measuredAt, m.source, m.deviceName, m.notes, values));
        }
        return result;
    }

    private static List<ExportedPersonalRecord> exportPersonalRecords(
            SyncDao syncDao,
            ExerciseDao exerciseDao,
            String userId,
            Map<String, String> exerciseNames) {
        List<PersonalRecordEntity> raw = syncDao.findAllPersonalRecords(userId);
        List<ExportedPersonalRecord> result = new ArrayList<>(raw.size());
        for (PersonalRecordEntity pr : raw) {
            String exName = resolveExerciseName(syncDao, exerciseDao, exerciseNames, pr.exerciseId);
            result.add(new ExportedPersonalRecord(
                    pr.id, pr.exerciseId, exName, pr.recordType, pr.value,
                    pr.weightGrams, pr.reps, pr.loadBasis, pr.sessionId,
                    pr.achievedAt, pr.isBaseline));
        }
        return result;
    }

    private static List<ExportedRoutine> exportRoutines(SyncDao syncDao, String userId) {
        List<RoutineEntity> all = syncDao.findAllRoutines(userId);
        List<RoutineAdjustmentEntity> allAdjustments = syncDao.findAllRoutineAdjustments(userId);
        Map<String, List<ExportedRoutineAdjustment>> adjustmentsByRoutine = new HashMap<>();
        for (RoutineAdjustmentEntity adj : allAdjustments) {
            adjustmentsByRoutine
                    .computeIfAbsent(adj.routineId, k -> new ArrayList<>())
                    .add(new ExportedRoutineAdjustment(
                            adj.id, adj.kind, adj.effectiveDate, adj.days,
                            adj.templateId, adj.sessionId, adj.createdAt));
        }

        List<ExportedRoutine> result = new ArrayList<>();
        for (RoutineEntity r : all) {
            if (r.deletedAt != null) {
                continue;
            }
            List<RoutineSlotEntity> rawSlots = syncDao.findRoutineSlots(r.id);
            List<ExportedRoutineSlot> slots = new ArrayList<>(rawSlots.size());
            for (RoutineSlotEntity s : rawSlots) {
                slots.add(new ExportedRoutineSlot(s.dayIndex, s.templateId, s.label));
            }
            result.add(new ExportedRoutine(
                    r.id, r.name, r.kind, r.anchorDate, r.isActive,
                    r.reminderEnabled, r.reminderTime, r.reminderLeadMinutes,
                    slots,
                    adjustmentsByRoutine.getOrDefault(r.id, Collections.emptyList())));
        }
        result.sort(Comparator.comparing(ExportedRoutine::name).thenComparing(ExportedRoutine::id));
        return result;
    }

    private static List<ExportedGoal> exportGoals(SyncDao syncDao, String userId) {
        List<GoalEntity> all = syncDao.findAllGoals(userId);
        List<ExportedGoal> result = new ArrayList<>();
        for (GoalEntity g : all) {
            if (g.deletedAt != null) {
                continue;
            }
            result.add(new ExportedGoal(g.id, g.kind, g.target, g.startsOn, g.endsOn, g.isActive));
        }
        result.sort(Comparator.comparing(ExportedGoal::startsOn).thenComparing(ExportedGoal::id));
        return result;
    }

    private static List<ExportedAchievement> exportAchievements(
            SyncDao syncDao, AchievementDao achievementDao, String userId) {
        Map<String, AchievementDefinitionEntity> defsById = new HashMap<>();
        for (AchievementDefinitionEntity def : achievementDao.findActiveDefinitions()) {
            defsById.put(def.id, def);
        }
        Map<String, AchievementTierEntity> tiersById = new HashMap<>();
        for (AchievementTierEntity tier : achievementDao.findAllTiers()) {
            tiersById.put(tier.id, tier);
        }

        List<UserAchievementEntity> raw = syncDao.findAllUserAchievements(userId);
        List<ExportedAchievement> result = new ArrayList<>(raw.size());
        for (UserAchievementEntity ua : raw) {
            AchievementDefinitionEntity def = defsById.get(ua.definitionId);
            AchievementTierEntity tier = tiersById.get(ua.tierId);
            result.add(new ExportedAchievement(
                    def != null ? def.code : ua.definitionId,
                    def != null ? def.name : ua.definitionId,
                    tier != null ? tier.level : 0,
                    tier != null ? tier.name : ua.tierId,
                    ua.unlockedAt,
                    ua.sessionId));
        }
        return result;
    }

    private static String resolveExerciseName(
            SyncDao syncDao,
            ExerciseDao exerciseDao,
            Map<String, String> cache,
            String exerciseId) {
        String cached = cache.get(exerciseId);
        if (cached != null) {
            return cached;
        }
        ExerciseEntity found = exerciseDao.findVisibleById(exerciseId);
        if (found == null) {
            found = syncDao.findExerciseAny(exerciseId);
        }
        String name = found != null ? found.name : exerciseId;
        cache.put(exerciseId, name);
        return name;
    }

    @Nullable
    private static String techniqueCode(
            Map<String, TrainingTechniqueEntity> byId, @Nullable String techniqueId) {
        if (techniqueId == null) {
            return null;
        }
        TrainingTechniqueEntity t = byId.get(techniqueId);
        return t != null ? t.code : null;
    }

    private static void writeUtf8(OutputStreamOpener opener, String content) throws IOException {
        try (OutputStream out = opener.open()) {
            if (out == null) {
                throw new IOException("Could not open destination output stream");
            }
            out.write(content.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    private static String readUtf8Bounded(InputStreamOpener opener, int maxBytes) throws IOException {
        try (InputStream in = opener.open()) {
            if (in == null) {
                throw new IOException("Could not open backup input stream");
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(chunk)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new BackupParseException(
                            BackupParseException.Reason.FILE_TOO_LARGE,
                            "Backup exceeds max size of " + maxBytes + " bytes");
                }
                buffer.write(chunk, 0, read);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static Map<String, String> indexMuscles(CatalogDao catalogDao) {
        Map<String, String> map = new HashMap<>();
        for (MuscleEntity m : catalogDao.findAllMuscles()) {
            map.put(m.code, m.id);
        }
        return map;
    }

    private static Map<String, String> indexEquipment(CatalogDao catalogDao) {
        Map<String, String> map = new HashMap<>();
        for (EquipmentEntity eq : catalogDao.findAllEquipment()) {
            map.put(eq.code, eq.id);
        }
        return map;
    }

    private static Map<TechniqueScope, Map<String, String>> indexTechniques(
            CatalogDao catalogDao, String userId) {
        Map<TechniqueScope, Map<String, String>> byScope = new EnumMap<>(TechniqueScope.class);
        for (TrainingTechniqueEntity t : catalogDao.findAllTechniques()) {
            if (!t.isActive || t.scope == null || t.code == null) {
                continue;
            }
            if (t.ownerUserId != null && !userId.equals(t.ownerUserId)) {
                continue;
            }
            Map<String, String> byCode = byScope.computeIfAbsent(t.scope, k -> new HashMap<>());
            if (t.ownerUserId == null || !byCode.containsKey(t.code)) {
                byCode.put(t.code, t.id);
            }
        }
        return byScope;
    }

    @Nullable
    private static String resolveTechniqueId(
            Map<TechniqueScope, Map<String, String>> techniquesByScope,
            TechniqueScope expectedScope,
            @Nullable String code,
            ImportCounters counts) {
        if (code == null) {
            return null;
        }
        Map<String, String> byCode = techniquesByScope.get(expectedScope);
        String id = byCode == null ? null : byCode.get(code);
        if (id == null) {
            counts.skippedUnresolved++;
        }
        return id;
    }

    private static Map<String, String> indexMetrics(BodyMeasurementDao bodyDao) {
        for (BodyMetricDefinitionEntity def : BodyMetricDefinitionEntity.allBundled()) {
            bodyDao.insertDefinitionIfAbsent(def);
        }
        Map<String, String> map = new HashMap<>();
        for (BodyMetricDefinitionEntity def : bodyDao.findAllDefinitions()) {
            map.put(def.code, def.id);
        }
        return map;
    }

    private static void importCustomExercises(
            SyncDao syncDao,
            String userId,
            long now,
            List<ExportedExercise> exercises,
            Map<String, String> muscleIdByCode,
            Map<String, String> equipmentIdByCode,
            ImportCounters counts) {
        for (ExportedExercise ex : exercises) {
            if (syncDao.exerciseExists(ex.id())) {
                counts.skippedExisting++;
                continue;
            }
            ExerciseEntity entity = new ExerciseEntity();
            entity.id = ex.id();
            entity.ownerUserId = userId;
            entity.name = ex.name();
            entity.aliases = ex.aliases();
            String combined = ex.aliases() == null || ex.aliases().trim().isEmpty()
                    ? ex.name()
                    : ex.name() + " " + ex.aliases();
            entity.searchText = TextNormalizer.normalize(combined);
            entity.description = ex.description();
            entity.instructions = ex.instructions();
            entity.tips = ex.tips();
            entity.commonMistakes = ex.commonMistakes();
            entity.notes = ex.notes();
            entity.trackingType = ex.trackingType();
            entity.loadBasis = ex.loadBasis();
            entity.implementCount = ex.implementCount();
            entity.laterality = ex.laterality();
            entity.isActive = true;
            entity.createdAt = ex.createdAtMs() > 0L ? ex.createdAtMs() : now;
            entity.updatedAt = now;
            entity.syncStatus = SyncStatus.PENDING;
            entity.serverVersion = null;
            syncDao.insertExercise(entity);

            List<ExerciseMuscleEntity> muscles = new ArrayList<>();
            Set<String> seenMuscleIds = new HashSet<>();
            addMuscleLinks(ex.id(), MuscleRole.PRIMARY, ex.primaryMuscleCodes(),
                    muscleIdByCode, seenMuscleIds, muscles, counts);
            addMuscleLinks(ex.id(), MuscleRole.SECONDARY, ex.secondaryMuscleCodes(),
                    muscleIdByCode, seenMuscleIds, muscles, counts);
            if (!muscles.isEmpty()) {
                syncDao.insertExerciseMuscles(muscles);
            }

            List<ExerciseEquipmentEntity> equipment = new ArrayList<>();
            Set<String> seenEquipmentIds = new HashSet<>();
            List<String> eqCodes = ex.equipmentCodes();
            for (int i = 0; i < eqCodes.size(); i++) {
                String eqId = equipmentIdByCode.get(eqCodes.get(i));
                if (eqId == null) {
                    counts.skippedUnresolved++;
                    continue;
                }
                if (!seenEquipmentIds.add(eqId)) {
                    continue;
                }
                ExerciseEquipmentEntity link = new ExerciseEquipmentEntity();
                link.exerciseId = ex.id();
                link.equipmentId = eqId;
                link.isPrimary = equipment.isEmpty();
                equipment.add(link);
            }
            if (!equipment.isEmpty()) {
                syncDao.insertExerciseEquipment(equipment);
            }
            counts.customExercisesImported++;
        }
    }

    private static void addMuscleLinks(
            String exerciseId,
            MuscleRole role,
            List<String> codes,
            Map<String, String> muscleIdByCode,
            Set<String> seenMuscleIds,
            List<ExerciseMuscleEntity> out,
            ImportCounters counts) {
        int sortOrder = 0;
        for (String code : codes) {
            String muscleId = muscleIdByCode.get(code);
            if (muscleId == null) {
                counts.skippedUnresolved++;
                continue;
            }
            if (!seenMuscleIds.add(muscleId)) {
                continue;
            }
            ExerciseMuscleEntity link = new ExerciseMuscleEntity();
            link.exerciseId = exerciseId;
            link.muscleId = muscleId;
            link.role = role;
            link.sortOrder = sortOrder++;
            out.add(link);
        }
    }

    private static void importTemplates(
            SyncDao syncDao,
            String userId,
            long now,
            List<ExportedTemplate> templates,
            Map<TechniqueScope, Map<String, String>> techniquesByScope,
            ImportCounters counts) {
        int nextSortOrder = syncDao.findAllTemplates(userId).size();
        for (ExportedTemplate tpl : templates) {
            if (syncDao.templateExists(tpl.id())) {
                counts.skippedExisting++;
                continue;
            }
            WorkoutTemplateEntity entity = new WorkoutTemplateEntity();
            entity.id = tpl.id();
            entity.ownerUserId = userId;
            entity.name = tpl.name();
            entity.description = tpl.description();
            entity.notes = tpl.notes();
            entity.sortOrder = nextSortOrder++;
            entity.archivedAt = tpl.archivedAtMs();
            entity.origin = tpl.origin();
            entity.createdAt = tpl.createdAtMs() > 0L ? tpl.createdAtMs() : now;
            entity.updatedAt = now;
            entity.syncStatus = SyncStatus.PENDING;
            entity.serverVersion = null;
            syncDao.insertTemplate(entity);

            Map<String, String> groupIdMap = new HashMap<>();
            List<TemplateExerciseGroupEntity> groups = new ArrayList<>(tpl.groups().size());
            for (ExportedTemplateGroup g : tpl.groups()) {
                String newGroupId = Ids.newId();
                groupIdMap.put(g.id(), newGroupId);
                TemplateExerciseGroupEntity ge = new TemplateExerciseGroupEntity();
                ge.id = newGroupId;
                ge.templateId = tpl.id();
                ge.label = g.label();
                ge.techniqueId = resolveTechniqueId(
                        techniquesByScope, TechniqueScope.GROUP, g.techniqueCode(), counts);
                ge.restAfterRoundSeconds = g.restAfterRoundSeconds();
                ge.position = g.position();
                groups.add(ge);
            }
            if (!groups.isEmpty()) {
                syncDao.insertTemplateGroups(groups);
            }

            List<TemplateExerciseEntity> exercises = new ArrayList<>();
            List<TemplateSetEntity> sets = new ArrayList<>();
            for (ExportedTemplateExercise te : tpl.exercises()) {
                if (!syncDao.exerciseVisibleToUser(te.exerciseId(), userId)) {
                    counts.skippedUnresolved++;
                    continue;
                }
                TemplateExerciseEntity tee = new TemplateExerciseEntity();
                tee.id = Ids.newId();
                tee.templateId = tpl.id();
                tee.exerciseId = te.exerciseId();
                tee.groupId = te.groupId() == null ? null : groupIdMap.get(te.groupId());
                tee.position = te.position();
                tee.restSeconds = te.restSeconds();
                tee.notes = te.notes();
                tee.sideMode = te.sideMode();
                tee.techniqueId = resolveTechniqueId(
                        techniquesByScope, TechniqueScope.EXERCISE, te.techniqueCode(), counts);
                exercises.add(tee);

                for (ExportedTemplateSet ts : te.sets()) {
                    TemplateSetEntity tse = new TemplateSetEntity();
                    tse.id = Ids.newId();
                    tse.templateExerciseId = tee.id;
                    tse.position = ts.position();
                    tse.targetRepsMin = ts.targetRepsMin();
                    tse.targetRepsMax = ts.targetRepsMax();
                    tse.targetWeightGrams = ts.targetWeightGrams();
                    tse.targetDurationSeconds = ts.targetDurationSeconds();
                    tse.restSeconds = ts.restSeconds();
                    tse.techniqueId = resolveTechniqueId(
                            techniquesByScope, TechniqueScope.SET, ts.techniqueCode(), counts);
                    sets.add(tse);
                }
            }
            if (!exercises.isEmpty()) {
                syncDao.insertTemplateExercises(exercises);
            }
            if (!sets.isEmpty()) {
                syncDao.insertTemplateSets(sets);
            }
            counts.templatesImported++;
        }
    }

    private static void importRoutines(
            SyncDao syncDao,
            String userId,
            long now,
            List<ExportedRoutine> routines,
            ImportCounters counts) {
        boolean hasActiveRoutine = syncDao.hasActiveRoutine(userId);
        for (ExportedRoutine r : routines) {
            if (syncDao.routineExists(r.id())) {
                counts.skippedExisting++;
                continue;
            }
            boolean active = r.isActive() && !hasActiveRoutine;
            if (active) {
                hasActiveRoutine = true;
            }
            RoutineEntity entity = new RoutineEntity();
            entity.id = r.id();
            entity.ownerUserId = userId;
            entity.name = r.name();
            entity.kind = r.kind();
            entity.anchorDate = r.anchorDate();
            entity.isActive = active;
            entity.reminderEnabled = r.reminderEnabled();
            entity.reminderTime = r.reminderTime() != null ? r.reminderTime() : "07:00";
            entity.reminderLeadMinutes = r.reminderLeadMinutes();
            entity.createdAt = now;
            entity.updatedAt = now;
            entity.syncStatus = SyncStatus.PENDING;
            entity.serverVersion = null;
            syncDao.insertRoutine(entity);

            List<RoutineSlotEntity> slots = new ArrayList<>(r.slots().size());
            Set<Integer> seenDayIndexes = new HashSet<>();
            for (ExportedRoutineSlot slot : r.slots()) {
                if (!seenDayIndexes.add(slot.dayIndex())) {
                    counts.skippedUnresolved++;
                    continue;
                }
                RoutineSlotEntity se = new RoutineSlotEntity();
                se.id = Ids.newId();
                se.routineId = r.id();
                se.dayIndex = slot.dayIndex();
                se.templateId = slot.templateId() != null && syncDao.templateOwnedBy(slot.templateId(), userId)
                        ? slot.templateId()
                        : null;
                se.label = slot.label();
                slots.add(se);
            }
            if (!slots.isEmpty()) {
                syncDao.insertRoutineSlots(slots);
            }
            counts.routinesImported++;
        }
    }

    private static void importCompletedSessions(
            SyncDao syncDao,
            String userId,
            long now,
            List<ExportedSession> sessions,
            Map<TechniqueScope, Map<String, String>> techniquesByScope,
            ImportCounters counts) {
        for (ExportedSession s : sessions) {
            if (syncDao.sessionExists(s.id())) {
                counts.skippedExisting++;
                continue;
            }
            WorkoutSessionEntity entity = new WorkoutSessionEntity();
            entity.id = s.id();
            entity.ownerUserId = userId;
            entity.templateId = s.templateId() != null && syncDao.templateOwnedBy(s.templateId(), userId)
                    ? s.templateId()
                    : null;
            entity.routineId = s.routineId() != null && syncDao.routineOwnedBy(s.routineId(), userId)
                    ? s.routineId()
                    : null;
            entity.routineDate = entity.routineId != null ? s.routineDate() : null;
            entity.name = s.name();
            entity.notes = s.notes();
            entity.status = SessionStatus.COMPLETED;
            entity.startedAt = s.startedAtMs();
            entity.endedAt = s.endedAtMs();
            entity.timeZone = s.timeZone();
            entity.localDate = s.localDate();
            entity.totalPausedMs = s.totalPausedMs();
            entity.rating = s.rating();
            entity.createdAt = s.startedAtMs();
            entity.updatedAt = now;
            entity.syncStatus = SyncStatus.PENDING;
            entity.serverVersion = null;
            syncDao.insertSession(entity);

            Map<String, String> groupIdMap = new HashMap<>();
            List<SessionExerciseGroupEntity> groups = new ArrayList<>(s.groups().size());
            for (ExportedSessionGroup g : s.groups()) {
                String newGroupId = Ids.newId();
                groupIdMap.put(g.id(), newGroupId);
                SessionExerciseGroupEntity ge = new SessionExerciseGroupEntity();
                ge.id = newGroupId;
                ge.sessionId = s.id();
                ge.label = g.label();
                String resolvedGroupTechId = resolveTechniqueId(
                        techniquesByScope, TechniqueScope.GROUP, g.techniqueCode(), counts);
                ge.techniqueCode = resolvedGroupTechId != null ? g.techniqueCode() : null;
                ge.techniqueId = resolvedGroupTechId;
                ge.restAfterRoundSeconds = g.restAfterRoundSeconds();
                ge.position = g.position();
                groups.add(ge);
            }
            if (!groups.isEmpty()) {
                syncDao.insertSessionGroups(groups);
            }

            List<SessionExerciseEntity> exercises = new ArrayList<>();
            List<SetLogEntity> setLogs = new ArrayList<>();
            for (ExportedSessionExercise se : s.exercises()) {
                if (!syncDao.exerciseVisibleToUser(se.exerciseId(), userId)) {
                    counts.skippedUnresolved++;
                    continue;
                }
                SessionExerciseEntity see = new SessionExerciseEntity();
                see.id = Ids.newId();
                see.sessionId = s.id();
                see.exerciseId = se.exerciseId();
                see.groupId = se.groupId() == null ? null : groupIdMap.get(se.groupId());
                see.position = se.position();
                see.exerciseName = se.exerciseName();
                see.trackingType = se.trackingType();
                see.loadBasis = se.loadBasis();
                see.implementCount = se.implementCount();
                see.laterality = se.laterality();
                see.sideMode = se.sideMode();
                see.restSeconds = se.restSeconds();
                see.permanentNotes = se.permanentNotes();
                see.notes = se.notes();
                see.techniqueId = resolveTechniqueId(
                        techniquesByScope, TechniqueScope.EXERCISE, se.techniqueCode(), counts);
                exercises.add(see);

                Map<Integer, String> parentIdsBySetNumber = new HashMap<>();
                Map<String, Integer> childCountsByParent = new HashMap<>();
                int parentPos = 0;
                for (ExportedSetLog sl : se.sets()) {
                    if (sl.dropStage() == 0) {
                        SetLogEntity sle = buildSetLogEntity(
                                see.id, null, parentPos++, sl, techniquesByScope, counts);
                        parentIdsBySetNumber.put(sl.setNumber(), sle.id);
                        setLogs.add(sle);
                    }
                }
                for (ExportedSetLog sl : se.sets()) {
                    if (sl.dropStage() > 0) {
                        String parentId = parentIdsBySetNumber.get(sl.setNumber());
                        if (parentId == null) {
                            counts.skippedUnresolved++;
                            continue;
                        }
                        int childPos = childCountsByParent.getOrDefault(parentId, 0);
                        childCountsByParent.put(parentId, childPos + 1);
                        setLogs.add(buildSetLogEntity(
                                see.id, parentId, childPos, sl, techniquesByScope, counts));
                    }
                }
            }
            if (!exercises.isEmpty()) {
                syncDao.insertSessionExercises(exercises);
            }
            if (!setLogs.isEmpty()) {
                syncDao.insertSetLogs(setLogs);
            }
            counts.sessionsImported++;
        }
    }

    private static SetLogEntity buildSetLogEntity(
            String sessionExerciseId,
            @Nullable String parentSetId,
            int position,
            ExportedSetLog sl,
            Map<TechniqueScope, Map<String, String>> techniquesByScope,
            ImportCounters counts) {
        SetLogEntity entity = new SetLogEntity();
        entity.id = Ids.newId();
        entity.sessionExerciseId = sessionExerciseId;
        entity.parentSetId = parentSetId;
        entity.position = position;
        entity.techniqueId = resolveTechniqueId(
                techniquesByScope, TechniqueScope.SET, sl.techniqueCode(), counts);
        entity.plannedRepsMin = sl.plannedRepsMin();
        entity.plannedRepsMax = sl.plannedRepsMax();
        entity.plannedWeightGrams = sl.plannedWeightGrams();
        entity.plannedDurationSeconds = sl.plannedDurationSeconds();
        entity.plannedRestSeconds = sl.plannedRestSeconds();
        entity.weightGrams = sl.weightGrams();
        entity.reps = sl.reps();
        entity.repsLeft = sl.repsLeft();
        entity.repsRight = sl.repsRight();
        entity.durationSeconds = sl.durationSeconds();
        entity.status = sl.status();
        entity.completedAt = sl.completedAtMs();
        entity.notes = sl.notes();
        return entity;
    }

    private static void importRoutineAdjustments(
            SyncDao syncDao,
            String userId,
            List<ExportedRoutine> routines,
            ImportCounters counts) {
        for (ExportedRoutine r : routines) {
            if (!syncDao.routineOwnedBy(r.id(), userId)) {
                for (ExportedRoutineAdjustment adj : r.adjustments()) {
                    if (syncDao.routineAdjustmentExists(adj.id())) {
                        counts.skippedExisting++;
                    } else {
                        counts.skippedUnresolved++;
                    }
                }
                continue;
            }
            for (ExportedRoutineAdjustment adj : r.adjustments()) {
                if (syncDao.routineAdjustmentExists(adj.id())) {
                    counts.skippedExisting++;
                    continue;
                }
                RoutineAdjustmentEntity entity = new RoutineAdjustmentEntity();
                entity.id = adj.id();
                entity.routineId = r.id();
                entity.kind = adj.kind();
                entity.effectiveDate = adj.effectiveDate();
                entity.days = adj.days();
                entity.templateId = adj.templateId() != null && syncDao.templateOwnedBy(adj.templateId(), userId)
                        ? adj.templateId()
                        : null;
                entity.sessionId = adj.sessionId() != null && syncDao.sessionOwnedBy(adj.sessionId(), userId)
                        ? adj.sessionId()
                        : null;
                entity.createdAt = adj.createdAtMs();
                entity.syncStatus = SyncStatus.PENDING;
                syncDao.insertRoutineAdjustmentIfAbsent(entity);
            }
        }
    }

    private static void importBodyMeasurements(
            SyncDao syncDao,
            String userId,
            long now,
            List<ExportedBodyMeasurement> measurements,
            Map<String, String> metricIdByCode,
            ImportCounters counts) {
        for (ExportedBodyMeasurement m : measurements) {
            if (syncDao.bodyMeasurementExists(m.id())) {
                counts.skippedExisting++;
                continue;
            }
            BodyMeasurementEntity entity = new BodyMeasurementEntity();
            entity.id = m.id();
            entity.ownerUserId = userId;
            entity.measuredAt = m.measuredAtMs();
            entity.localDate = m.localDate();
            entity.source = m.source();
            entity.deviceName = m.deviceName();
            entity.notes = m.notes();
            entity.createdAt = m.measuredAtMs() > 0L ? m.measuredAtMs() : now;
            entity.updatedAt = now;
            entity.syncStatus = SyncStatus.PENDING;
            entity.serverVersion = null;
            syncDao.insertBodyMeasurement(entity);

            List<BodyMetricValueEntity> values = new ArrayList<>();
            Set<String> seenMetricIds = new HashSet<>();
            for (ExportedBodyMetricValue v : m.values()) {
                String metricId = metricIdByCode.get(v.metricCode());
                if (metricId == null || !seenMetricIds.add(metricId)) {
                    counts.skippedUnresolved++;
                    continue;
                }
                BodyMetricValueEntity bmv = new BodyMetricValueEntity();
                bmv.id = Ids.newId();
                bmv.measurementId = m.id();
                bmv.metricId = metricId;
                bmv.value = v.value();
                values.add(bmv);
            }
            if (!values.isEmpty()) {
                syncDao.insertBodyMetricValues(values);
            }
            counts.bodyMeasurementsImported++;
        }
    }

    private static void importGoals(
            SyncDao syncDao,
            String userId,
            long now,
            List<ExportedGoal> goals,
            ImportCounters counts) {
        boolean hasActiveGoal = syncDao.hasActiveGoal(userId);
        for (ExportedGoal g : goals) {
            if (syncDao.goalExists(g.id())) {
                counts.skippedExisting++;
                continue;
            }
            boolean active = g.isActive() && !hasActiveGoal;
            if (active) {
                hasActiveGoal = true;
            }
            GoalEntity entity = new GoalEntity();
            entity.id = g.id();
            entity.ownerUserId = userId;
            entity.kind = g.kind();
            entity.target = g.target();
            entity.startsOn = g.startsOn();
            entity.endsOn = g.endsOn();
            entity.isActive = active;
            entity.createdAt = now;
            entity.updatedAt = now;
            entity.syncStatus = SyncStatus.PENDING;
            entity.serverVersion = null;
            syncDao.insertGoal(entity);
            counts.goalsImported++;
        }
    }

    private static void importPersonalRecords(
            SyncDao syncDao,
            String userId,
            List<ExportedPersonalRecord> records,
            ImportCounters counts) {
        for (ExportedPersonalRecord pr : records) {
            if (syncDao.personalRecordExists(pr.id())) {
                counts.skippedExisting++;
                continue;
            }
            if (!syncDao.exerciseVisibleToUser(pr.exerciseId(), userId)
                    || !syncDao.sessionOwnedBy(pr.sessionId(), userId)) {
                counts.skippedUnresolved++;
                continue;
            }
            PersonalRecordEntity entity = new PersonalRecordEntity();
            entity.id = pr.id();
            entity.ownerUserId = userId;
            entity.exerciseId = pr.exerciseId();
            entity.recordType = pr.recordType();
            entity.value = pr.value();
            entity.weightGrams = pr.weightGrams();
            entity.reps = pr.reps();
            entity.loadBasis = pr.loadBasis();
            entity.sessionId = pr.sessionId();
            entity.setLogId = null;
            entity.achievedAt = pr.achievedAtMs();
            entity.isBaseline = pr.isBaseline();
            entity.syncStatus = SyncStatus.PENDING;
            syncDao.insertPersonalRecordIfAbsent(entity);
            counts.personalRecordsImported++;
        }
    }

    private static void importAchievements(
            SyncDao syncDao,
            AchievementDao achievementDao,
            String userId,
            List<ExportedAchievement> achievements,
            ImportCounters counts) {
        Map<String, AchievementDefinitionEntity> defByCode = new HashMap<>();
        for (AchievementDefinitionEntity def : achievementDao.findActiveDefinitions()) {
            defByCode.put(def.code, def);
        }
        Map<String, String> tierIdByDefAndLevel = new HashMap<>();
        for (AchievementTierEntity tier : achievementDao.findAllTiers()) {
            tierIdByDefAndLevel.put(tier.definitionId + ":" + tier.level, tier.id);
        }
        Set<String> alreadyUnlocked = new HashSet<>();
        for (UserAchievementEntity existing : achievementDao.findUnlockedForUser(userId)) {
            alreadyUnlocked.add(existing.definitionId + ":" + existing.tierId);
        }

        for (ExportedAchievement a : achievements) {
            AchievementDefinitionEntity def = defByCode.get(a.definitionCode());
            if (def == null) {
                counts.skippedUnresolved++;
                continue;
            }
            String tierId = tierIdByDefAndLevel.get(def.id + ":" + a.tierLevel());
            if (tierId == null) {
                counts.skippedUnresolved++;
                continue;
            }
            String pairKey = def.id + ":" + tierId;
            if (!alreadyUnlocked.add(pairKey)) {
                counts.skippedExisting++;
                continue;
            }
            UserAchievementEntity entity = new UserAchievementEntity();
            entity.id = Ids.newId();
            entity.ownerUserId = userId;
            entity.definitionId = def.id;
            entity.tierId = tierId;
            entity.unlockedAt = a.unlockedAtMs();
            entity.sessionId = a.sessionId() != null && syncDao.sessionOwnedBy(a.sessionId(), userId)
                    ? a.sessionId()
                    : null;
            entity.syncStatus = SyncStatus.PENDING;
            syncDao.insertUserAchievementIfAbsent(entity);
            counts.achievementsImported++;
        }
    }

    private static void importSettings(
            SyncDao syncDao,
            String userId,
            List<ExportedSetting> settings,
            ImportCounters counts) {
        for (ExportedSetting s : settings) {
            if (s.value() == null) {
                continue;
            }
            if (syncDao.findUserSetting(userId, s.key()) != null) {
                counts.skippedExisting++;
                continue;
            }
            syncDao.upsertUserSetting(new UserSettingEntity(userId, s.key(), s.value(), s.updatedAtMs()));
            counts.settingsImported++;
        }
    }

    private static final class ImportCounters {
        int templatesImported;
        int sessionsImported;
        int bodyMeasurementsImported;
        int customExercisesImported;
        int routinesImported;
        int goalsImported;
        int personalRecordsImported;
        int achievementsImported;
        int settingsImported;
        int skippedExisting;
        int skippedUnresolved;

        BackupImportReport toReport() {
            return new BackupImportReport(
                    templatesImported,
                    sessionsImported,
                    bodyMeasurementsImported,
                    customExercisesImported,
                    routinesImported,
                    goalsImported,
                    personalRecordsImported,
                    achievementsImported,
                    settingsImported,
                    skippedExisting,
                    skippedUnresolved);
        }
    }
}
