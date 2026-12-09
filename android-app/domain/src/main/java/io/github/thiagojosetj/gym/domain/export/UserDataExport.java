package io.github.thiagojosetj.gym.domain.export;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordType;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;

/**
 * Immutable, offline-first snapshot of a single user's FlowGym data for readable JSON backup and
 * CSV workout history export (ADR-0050).
 *
 * <p>Never includes authentication tokens, account passwords, email addresses, or internal sync
 * credentials. Compatible with Android API 28+ without core library desugaring.
 */
public record UserDataExport(
        int schemaVersion,
        long exportedAtEpochMs,
        String exportedOnLocalDate,
        WeightUnit displayWeightUnit,
        String displayName,
        List<ExportedSetting> settings,
        List<ExportedExercise> customExercises,
        List<ExportedTemplate> templates,
        List<ExportedSession> completedSessions,
        List<ExportedBodyMeasurement> bodyMeasurements,
        List<ExportedPersonalRecord> personalRecords,
        List<ExportedRoutine> routines,
        List<ExportedGoal> goals,
        List<ExportedAchievement> achievements
) {
    public static final int SCHEMA_VERSION = 1;

    public UserDataExport {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be positive");
        }
        if (exportedOnLocalDate == null || exportedOnLocalDate.trim().isEmpty()) {
            throw new IllegalArgumentException("exportedOnLocalDate is required");
        }
        if (displayWeightUnit == null) {
            displayWeightUnit = WeightUnit.KILOGRAM;
        }
        settings = copyList(settings);
        customExercises = copyList(customExercises);
        templates = copyList(templates);
        completedSessions = copyList(completedSessions);
        bodyMeasurements = copyList(bodyMeasurements);
        personalRecords = copyList(personalRecords);
        routines = copyList(routines);
        goals = copyList(goals);
        achievements = copyList(achievements);
    }

    public Summary summary() {
        return new Summary(
                templates.size(),
                completedSessions.size(),
                bodyMeasurements.size(),
                customExercises.size(),
                routines.size());
    }

    public record Summary(
            int templatesCount,
            int completedSessionsCount,
            int bodyMeasurementsCount,
            int customExercisesCount,
            int routinesCount
    ) {
        public boolean isEmpty() {
            return templatesCount == 0
                    && completedSessionsCount == 0
                    && bodyMeasurementsCount == 0
                    && customExercisesCount == 0
                    && routinesCount == 0;
        }
    }

    public record ExportedSetting(String key, String value, long updatedAtMs) {
    }

    public record ExportedExercise(
            String id,
            String name,
            String aliases,
            String description,
            String instructions,
            String tips,
            String commonMistakes,
            String notes,
            TrackingType trackingType,
            LoadBasis loadBasis,
            int implementCount,
            Laterality laterality,
            List<String> primaryMuscleCodes,
            List<String> secondaryMuscleCodes,
            List<String> equipmentCodes,
            long createdAtMs,
            long updatedAtMs
    ) {
        public ExportedExercise {
            primaryMuscleCodes = copyList(primaryMuscleCodes);
            secondaryMuscleCodes = copyList(secondaryMuscleCodes);
            equipmentCodes = copyList(equipmentCodes);
        }
    }

    public record ExportedTemplateGroup(
            String id,
            String label,
            String techniqueCode,
            int restAfterRoundSeconds,
            int position
    ) {
    }

    public record ExportedTemplateSet(
            int position,
            Integer targetRepsMin,
            Integer targetRepsMax,
            Long targetWeightGrams,
            Integer targetDurationSeconds,
            Integer restSeconds,
            String techniqueCode
    ) {
    }

    public record ExportedTemplateExercise(
            int position,
            String exerciseId,
            String exerciseName,
            String groupId,
            int restSeconds,
            String notes,
            SideMode sideMode,
            String techniqueCode,
            List<ExportedTemplateSet> sets
    ) {
        public ExportedTemplateExercise {
            sets = copyList(sets);
        }
    }

    public record ExportedTemplate(
            String id,
            String name,
            String description,
            String notes,
            TemplateOrigin origin,
            Long archivedAtMs,
            long createdAtMs,
            long updatedAtMs,
            List<ExportedTemplateGroup> groups,
            List<ExportedTemplateExercise> exercises
    ) {
        public ExportedTemplate {
            groups = copyList(groups);
            exercises = copyList(exercises);
        }
    }

    public record ExportedSessionGroup(
            String id,
            String label,
            String techniqueCode,
            int restAfterRoundSeconds,
            int position
    ) {
    }

    public record ExportedSetLog(
            int setNumber,
            int dropStage,
            String techniqueCode,
            boolean isWarmup,
            Integer plannedRepsMin,
            Integer plannedRepsMax,
            Long plannedWeightGrams,
            Integer plannedDurationSeconds,
            int plannedRestSeconds,
            Long weightGrams,
            Integer reps,
            Integer repsLeft,
            Integer repsRight,
            Integer durationSeconds,
            SetStatus status,
            Long completedAtMs,
            String notes
    ) {
    }

    public record ExportedSessionExercise(
            int position,
            String exerciseId,
            String exerciseName,
            String groupId,
            TrackingType trackingType,
            LoadBasis loadBasis,
            int implementCount,
            Laterality laterality,
            SideMode sideMode,
            int restSeconds,
            String permanentNotes,
            String notes,
            String techniqueCode,
            List<ExportedSetLog> sets
    ) {
        public ExportedSessionExercise {
            sets = copyList(sets);
        }
    }

    public record ExportedSession(
            String id,
            String templateId,
            String name,
            String localDate,
            String timeZone,
            long startedAtMs,
            Long endedAtMs,
            long totalPausedMs,
            Integer rating,
            String notes,
            String routineId,
            String routineDate,
            List<ExportedSessionGroup> groups,
            List<ExportedSessionExercise> exercises
    ) {
        public ExportedSession {
            groups = copyList(groups);
            exercises = copyList(exercises);
        }
    }

    public record ExportedBodyMetricValue(
            String metricCode,
            String metricName,
            String unit,
            double value
    ) {
    }

    public record ExportedBodyMeasurement(
            String id,
            String localDate,
            long measuredAtMs,
            String source,
            String deviceName,
            String notes,
            List<ExportedBodyMetricValue> values
    ) {
        public ExportedBodyMeasurement {
            values = copyList(values);
        }
    }

    public record ExportedPersonalRecord(
            String id,
            String exerciseId,
            String exerciseName,
            PersonalRecordType recordType,
            long value,
            Long weightGrams,
            Integer reps,
            LoadBasis loadBasis,
            String sessionId,
            long achievedAtMs,
            boolean isBaseline
    ) {
    }

    public record ExportedRoutineSlot(int dayIndex, String templateId, String label) {
    }

    public record ExportedRoutineAdjustment(
            String id,
            RoutineAdjustment.Kind kind,
            String effectiveDate,
            int days,
            String templateId,
            String sessionId,
            long createdAtMs
    ) {
    }

    public record ExportedRoutine(
            String id,
            String name,
            RoutineKind kind,
            String anchorDate,
            boolean isActive,
            boolean reminderEnabled,
            String reminderTime,
            int reminderLeadMinutes,
            List<ExportedRoutineSlot> slots,
            List<ExportedRoutineAdjustment> adjustments
    ) {
        public ExportedRoutine {
            slots = copyList(slots);
            adjustments = copyList(adjustments);
        }
    }

    public record ExportedGoal(
            String id,
            GoalKind kind,
            int target,
            String startsOn,
            String endsOn,
            boolean isActive
    ) {
    }

    public record ExportedAchievement(
            String definitionCode,
            String definitionName,
            int tierLevel,
            String tierName,
            long unlockedAtMs,
            String sessionId
    ) {
    }

    private static <T> List<T> copyList(List<T> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<>(source));
    }
}
