package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.AchievementDao;
import io.github.thiagojosetj.gym.data.local.dao.BodyMeasurementDao;
import io.github.thiagojosetj.gym.data.local.dao.ExerciseDao;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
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
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.TrainingTechniqueEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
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
import io.github.thiagojosetj.gym.domain.export.WorkoutHistoryCsvExporter;
import io.github.thiagojosetj.gym.domain.model.MuscleRole;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.ui.common.Today;

/**
 * Offline-first repository exporting a consistent, user-scoped snapshot of local training data to
 * human-readable JSON (full backup) and RFC 4180 CSV (workout set history) (ADR-0050).
 */
public final class ExportRepository {

    @FunctionalInterface
    public interface OutputStreamOpener {
        @Nullable
        OutputStream open() throws IOException;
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
}
