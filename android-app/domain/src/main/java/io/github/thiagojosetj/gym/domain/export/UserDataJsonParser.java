package io.github.thiagojosetj.gym.domain.export;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.domain.export.BackupParseException.Reason;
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
 * Pure Java strict RFC 8259 parser turning a FlowGym JSON backup back into a validated
 * {@link UserDataExport} snapshot (ADR-0051, zero external dependencies).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public final class UserDataJsonParser {

    public static final int MAX_JSON_BYTES = 16 * 1024 * 1024;
    public static final int MAX_DEPTH = 32;

    private UserDataJsonParser() {
    }

    public static UserDataExport parse(String json) {
        if (json == null) {
            throw new BackupParseException(Reason.INVALID_JSON, "JSON input must not be null");
        }
        int utf8Length = json.getBytes(StandardCharsets.UTF_8).length;
        if (utf8Length > MAX_JSON_BYTES) {
            throw new BackupParseException(
                    Reason.FILE_TOO_LARGE,
                    "Backup exceeds max size of " + MAX_JSON_BYTES + " bytes");
        }

        JsonReader reader = new JsonReader(json);
        Object rootRaw = reader.parseRoot();
        Map<String, Object> root = asObject(rootRaw, "$");

        int schemaVersion = reqInt(root, "schemaVersion");
        if (schemaVersion != UserDataExport.SCHEMA_VERSION) {
            throw new BackupParseException(
                    Reason.UNSUPPORTED_SCHEMA,
                    "Unsupported backup schemaVersion: " + schemaVersion);
        }

        long exportedAtEpochMs = optLongOrDefault(root, "exportedAtEpochMs", 0L);
        String exportedOnLocalDate = reqIsoDate(root, "exportedOnLocalDate");
        WeightUnit displayWeightUnit = optEnum(
                root, "displayWeightUnit", WeightUnit.class, WeightUnit.KILOGRAM);
        String displayName = optString(root, "displayName");

        List<ExportedSetting> settings = readArray(
                root, "settings", UserDataJsonParser::readSetting);
        List<ExportedExercise> customExercises = readArray(
                root, "customExercises", UserDataJsonParser::readExercise);
        List<ExportedTemplate> templates = readArray(
                root, "templates", UserDataJsonParser::readTemplate);
        List<ExportedSession> completedSessions = readArray(
                root, "completedSessions", UserDataJsonParser::readSession);
        List<ExportedBodyMeasurement> bodyMeasurements = readArray(
                root, "bodyMeasurements", UserDataJsonParser::readBodyMeasurement);
        List<ExportedPersonalRecord> personalRecords = readArray(
                root, "personalRecords", UserDataJsonParser::readPersonalRecord);
        List<ExportedRoutine> routines = readArray(
                root, "routines", UserDataJsonParser::readRoutine);
        List<ExportedGoal> goals = readArray(
                root, "goals", UserDataJsonParser::readGoal);
        List<ExportedAchievement> achievements = readArray(
                root, "achievements", UserDataJsonParser::readAchievement);

        return new UserDataExport(
                schemaVersion,
                exportedAtEpochMs,
                exportedOnLocalDate,
                displayWeightUnit,
                displayName,
                settings,
                customExercises,
                templates,
                completedSessions,
                bodyMeasurements,
                personalRecords,
                routines,
                goals,
                achievements);
    }

    private static ExportedSetting readSetting(Map<String, Object> obj) {
        return new ExportedSetting(
                reqNonEmptyString(obj, "key"),
                optString(obj, "value"),
                optLongOrDefault(obj, "updatedAtMs", 0L));
    }

    private static ExportedExercise readExercise(Map<String, Object> obj) {
        return new ExportedExercise(
                reqNonEmptyString(obj, "id"),
                reqNonEmptyString(obj, "name"),
                optString(obj, "aliases"),
                optString(obj, "description"),
                optString(obj, "instructions"),
                optString(obj, "tips"),
                optString(obj, "commonMistakes"),
                optString(obj, "notes"),
                reqEnum(obj, "trackingType", TrackingType.class),
                reqEnum(obj, "loadBasis", LoadBasis.class),
                reqPositiveInt(obj, "implementCount"),
                reqEnum(obj, "laterality", Laterality.class),
                readStringArray(obj, "primaryMuscleCodes"),
                readStringArray(obj, "secondaryMuscleCodes"),
                readStringArray(obj, "equipmentCodes"),
                optLongOrDefault(obj, "createdAtMs", 0L),
                optLongOrDefault(obj, "updatedAtMs", 0L));
    }

    private static ExportedTemplate readTemplate(Map<String, Object> obj) {
        return new ExportedTemplate(
                reqNonEmptyString(obj, "id"),
                reqNonEmptyString(obj, "name"),
                optString(obj, "description"),
                optString(obj, "notes"),
                optEnum(obj, "origin", TemplateOrigin.class, TemplateOrigin.CREATED),
                optLong(obj, "archivedAtMs"),
                optLongOrDefault(obj, "createdAtMs", 0L),
                optLongOrDefault(obj, "updatedAtMs", 0L),
                readArray(obj, "groups", UserDataJsonParser::readTemplateGroup),
                readArray(obj, "exercises", UserDataJsonParser::readTemplateExercise));
    }

    private static ExportedTemplateGroup readTemplateGroup(Map<String, Object> obj) {
        return new ExportedTemplateGroup(
                reqNonEmptyString(obj, "id"),
                reqNonEmptyString(obj, "label"),
                optString(obj, "techniqueCode"),
                optIntOrDefault(obj, "restAfterRoundSeconds", 0),
                optIntOrDefault(obj, "position", 0));
    }

    private static ExportedTemplateExercise readTemplateExercise(Map<String, Object> obj) {
        return new ExportedTemplateExercise(
                optIntOrDefault(obj, "position", 0),
                reqNonEmptyString(obj, "exerciseId"),
                optString(obj, "exerciseName"),
                optString(obj, "groupId"),
                optIntOrDefault(obj, "restSeconds", 0),
                optString(obj, "notes"),
                optEnum(obj, "sideMode", SideMode.class, SideMode.COMBINED),
                optString(obj, "techniqueCode"),
                readArray(obj, "sets", UserDataJsonParser::readTemplateSet));
    }

    private static ExportedTemplateSet readTemplateSet(Map<String, Object> obj) {
        Integer repsMin = optInt(obj, "targetRepsMin");
        Integer repsMax = optInt(obj, "targetRepsMax");
        validateRepRange(repsMin, repsMax, "targetRepsMin", "targetRepsMax");
        return new ExportedTemplateSet(
                optIntOrDefault(obj, "position", 0),
                repsMin,
                repsMax,
                optLong(obj, "targetWeightGrams"),
                optInt(obj, "targetDurationSeconds"),
                optInt(obj, "restSeconds"),
                optString(obj, "techniqueCode"));
    }

    private static ExportedSession readSession(Map<String, Object> obj) {
        long totalPausedMs = optLongOrDefault(obj, "totalPausedMs", 0L);
        if (totalPausedMs < 0L) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field 'totalPausedMs' must not be negative");
        }
        return new ExportedSession(
                reqNonEmptyString(obj, "id"),
                optString(obj, "templateId"),
                reqNonEmptyString(obj, "name"),
                reqIsoDate(obj, "localDate"),
                reqZoneId(obj, "timeZone"),
                reqLong(obj, "startedAtMs"),
                optLong(obj, "endedAtMs"),
                totalPausedMs,
                optRating(obj, "rating"),
                optString(obj, "notes"),
                optString(obj, "routineId"),
                optIsoDate(obj, "routineDate"),
                readArray(obj, "groups", UserDataJsonParser::readSessionGroup),
                readArray(obj, "exercises", UserDataJsonParser::readSessionExercise));
    }

    private static ExportedSessionGroup readSessionGroup(Map<String, Object> obj) {
        return new ExportedSessionGroup(
                reqNonEmptyString(obj, "id"),
                reqNonEmptyString(obj, "label"),
                optString(obj, "techniqueCode"),
                optIntOrDefault(obj, "restAfterRoundSeconds", 0),
                optIntOrDefault(obj, "position", 0));
    }

    private static ExportedSessionExercise readSessionExercise(Map<String, Object> obj) {
        return new ExportedSessionExercise(
                optIntOrDefault(obj, "position", 0),
                reqNonEmptyString(obj, "exerciseId"),
                reqNonEmptyString(obj, "exerciseName"),
                optString(obj, "groupId"),
                reqEnum(obj, "trackingType", TrackingType.class),
                reqEnum(obj, "loadBasis", LoadBasis.class),
                reqPositiveInt(obj, "implementCount"),
                reqEnum(obj, "laterality", Laterality.class),
                optEnum(obj, "sideMode", SideMode.class, SideMode.COMBINED),
                optIntOrDefault(obj, "restSeconds", 0),
                optString(obj, "permanentNotes"),
                optString(obj, "notes"),
                optString(obj, "techniqueCode"),
                readArray(obj, "sets", UserDataJsonParser::readSetLog));
    }

    private static ExportedSetLog readSetLog(Map<String, Object> obj) {
        Integer plannedRepsMin = optInt(obj, "plannedRepsMin");
        Integer plannedRepsMax = optInt(obj, "plannedRepsMax");
        validateRepRange(plannedRepsMin, plannedRepsMax, "plannedRepsMin", "plannedRepsMax");
        return new ExportedSetLog(
                optIntOrDefault(obj, "setNumber", 1),
                optIntOrDefault(obj, "dropStage", 0),
                optString(obj, "techniqueCode"),
                optBoolean(obj, "isWarmup", false),
                plannedRepsMin,
                plannedRepsMax,
                optLong(obj, "plannedWeightGrams"),
                optInt(obj, "plannedDurationSeconds"),
                optIntOrDefault(obj, "plannedRestSeconds", 0),
                optLong(obj, "weightGrams"),
                optInt(obj, "reps"),
                optInt(obj, "repsLeft"),
                optInt(obj, "repsRight"),
                optInt(obj, "durationSeconds"),
                reqEnum(obj, "status", SetStatus.class),
                optLong(obj, "completedAtMs"),
                optString(obj, "notes"));
    }

    private static ExportedBodyMeasurement readBodyMeasurement(Map<String, Object> obj) {
        return new ExportedBodyMeasurement(
                reqNonEmptyString(obj, "id"),
                reqIsoDate(obj, "localDate"),
                reqLong(obj, "measuredAtMs"),
                reqNonEmptyString(obj, "source"),
                optString(obj, "deviceName"),
                optString(obj, "notes"),
                readArray(obj, "values", UserDataJsonParser::readBodyMetricValue));
    }

    private static ExportedBodyMetricValue readBodyMetricValue(Map<String, Object> obj) {
        return new ExportedBodyMetricValue(
                reqNonEmptyString(obj, "metricCode"),
                optString(obj, "metricName"),
                optString(obj, "unit"),
                reqDouble(obj, "value"));
    }

    private static ExportedPersonalRecord readPersonalRecord(Map<String, Object> obj) {
        return new ExportedPersonalRecord(
                reqNonEmptyString(obj, "id"),
                reqNonEmptyString(obj, "exerciseId"),
                optString(obj, "exerciseName"),
                reqEnum(obj, "recordType", PersonalRecordType.class),
                reqLong(obj, "value"),
                optLong(obj, "weightGrams"),
                optInt(obj, "reps"),
                reqEnum(obj, "loadBasis", LoadBasis.class),
                reqNonEmptyString(obj, "sessionId"),
                reqLong(obj, "achievedAtMs"),
                optBoolean(obj, "isBaseline", false));
    }

    private static ExportedRoutine readRoutine(Map<String, Object> obj) {
        return new ExportedRoutine(
                reqNonEmptyString(obj, "id"),
                reqNonEmptyString(obj, "name"),
                reqEnum(obj, "kind", RoutineKind.class),
                reqIsoDate(obj, "anchorDate"),
                optBoolean(obj, "isActive", false),
                optBoolean(obj, "reminderEnabled", false),
                optHourMinute(obj, "reminderTime"),
                optIntOrDefault(obj, "reminderLeadMinutes", 15),
                readArray(obj, "slots", UserDataJsonParser::readRoutineSlot),
                readArray(obj, "adjustments", UserDataJsonParser::readRoutineAdjustment));
    }

    private static ExportedRoutineSlot readRoutineSlot(Map<String, Object> obj) {
        int dayIndex = optIntOrDefault(obj, "dayIndex", 0);
        if (dayIndex < 0) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field 'dayIndex' must be zero or positive");
        }
        return new ExportedRoutineSlot(
                dayIndex,
                optString(obj, "templateId"),
                optString(obj, "label"));
    }

    private static ExportedRoutineAdjustment readRoutineAdjustment(Map<String, Object> obj) {
        return new ExportedRoutineAdjustment(
                reqNonEmptyString(obj, "id"),
                reqEnum(obj, "kind", RoutineAdjustment.Kind.class),
                reqIsoDate(obj, "effectiveDate"),
                optIntOrDefault(obj, "days", 0),
                optString(obj, "templateId"),
                optString(obj, "sessionId"),
                optLongOrDefault(obj, "createdAtMs", 0L));
    }

    private static ExportedGoal readGoal(Map<String, Object> obj) {
        String startsOn = reqIsoDate(obj, "startsOn");
        String endsOn = optIsoDate(obj, "endsOn");
        if (endsOn != null && LocalDate.parse(endsOn).isBefore(LocalDate.parse(startsOn))) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE,
                    "Field 'endsOn' must not precede 'startsOn'");
        }
        return new ExportedGoal(
                reqNonEmptyString(obj, "id"),
                reqEnum(obj, "kind", GoalKind.class),
                reqPositiveInt(obj, "target"),
                startsOn,
                endsOn,
                optBoolean(obj, "isActive", false));
    }

    private static ExportedAchievement readAchievement(Map<String, Object> obj) {
        return new ExportedAchievement(
                reqNonEmptyString(obj, "definitionCode"),
                optString(obj, "definitionName"),
                reqInt(obj, "tierLevel"),
                optString(obj, "tierName"),
                reqLong(obj, "unlockedAtMs"),
                optString(obj, "sessionId"));
    }

    private interface ItemMapper<T> {
        T map(Map<String, Object> object);
    }

    private static <T> List<T> readArray(Map<String, Object> obj, String key, ItemMapper<T> mapper) {
        Object raw = obj.get(key);
        if (raw == null) {
            return Collections.emptyList();
        }
        if (!(raw instanceof List<?> list)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Expected JSON array for field '" + key + "'");
        }
        List<T> result = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            Map<String, Object> item = asObject(list.get(i), key + "[" + i + "]");
            result.add(mapper.map(item));
        }
        return Collections.unmodifiableList(result);
    }

    private static List<String> readStringArray(Map<String, Object> obj, String key) {
        Object raw = obj.get(key);
        if (raw == null) {
            return Collections.emptyList();
        }
        if (!(raw instanceof List<?> list)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Expected string array for field '" + key + "'");
        }
        List<String> result = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            Object elem = list.get(i);
            if (!(elem instanceof String s)) {
                throw new BackupParseException(
                        Reason.INVALID_VALUE,
                        "Expected string at '" + key + "[" + i + "]'");
            }
            result.add(s);
        }
        return Collections.unmodifiableList(result);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object raw, String path) {
        if (!(raw instanceof Map<?, ?> map)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Expected JSON object at " + path);
        }
        return (Map<String, Object>) map;
    }

    private static String reqNonEmptyString(Map<String, Object> obj, String key) {
        Object raw = obj.get(key);
        if (raw == null) {
            throw new BackupParseException(
                    Reason.MISSING_REQUIRED_FIELD, "Missing required field '" + key + "'");
        }
        if (!(raw instanceof String s) || s.trim().isEmpty()) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be a non-empty string");
        }
        return s;
    }

    private static String optString(Map<String, Object> obj, String key) {
        Object raw = obj.get(key);
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof String s)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be a string");
        }
        return s;
    }

    private static int reqInt(Map<String, Object> obj, String key) {
        Integer value = optInt(obj, key);
        if (value == null) {
            throw new BackupParseException(
                    Reason.MISSING_REQUIRED_FIELD, "Missing required field '" + key + "'");
        }
        return value;
    }

    private static Integer optInt(Map<String, Object> obj, String key) {
        Object raw = obj.get(key);
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof JsonNumber num)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be an integer");
        }
        return num.asInt(key);
    }

    private static int optIntOrDefault(Map<String, Object> obj, String key, int fallback) {
        Integer val = optInt(obj, key);
        return val != null ? val : fallback;
    }

    private static long reqLong(Map<String, Object> obj, String key) {
        Long value = optLong(obj, key);
        if (value == null) {
            throw new BackupParseException(
                    Reason.MISSING_REQUIRED_FIELD, "Missing required field '" + key + "'");
        }
        return value;
    }

    private static Long optLong(Map<String, Object> obj, String key) {
        Object raw = obj.get(key);
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof JsonNumber num)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be an integer");
        }
        return num.asLong(key);
    }

    private static long optLongOrDefault(Map<String, Object> obj, String key, long fallback) {
        Long val = optLong(obj, key);
        return val != null ? val : fallback;
    }

    private static double reqDouble(Map<String, Object> obj, String key) {
        Object raw = obj.get(key);
        if (raw == null) {
            throw new BackupParseException(
                    Reason.MISSING_REQUIRED_FIELD, "Missing required field '" + key + "'");
        }
        if (!(raw instanceof JsonNumber num)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be a number");
        }
        return num.asDouble(key);
    }

    private static boolean optBoolean(Map<String, Object> obj, String key, boolean fallback) {
        Object raw = obj.get(key);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Boolean b)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be a boolean");
        }
        return b;
    }

    private static <E extends Enum<E>> E reqEnum(Map<String, Object> obj, String key, Class<E> type) {
        String name = reqNonEmptyString(obj, key);
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE,
                    "Invalid " + type.getSimpleName() + " for '" + key + "': " + name);
        }
    }

    private static <E extends Enum<E>> E optEnum(
            Map<String, Object> obj, String key, Class<E> type, E fallback) {
        String name = optString(obj, key);
        if (name == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE,
                    "Invalid " + type.getSimpleName() + " for '" + key + "': " + name);
        }
    }

    private static String reqIsoDate(Map<String, Object> obj, String key) {
        String raw = reqNonEmptyString(obj, key);
        try {
            LocalDate.parse(raw);
            return raw;
        } catch (DateTimeParseException e) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Invalid ISO date for '" + key + "': " + raw);
        }
    }

    private static String optIsoDate(Map<String, Object> obj, String key) {
        String raw = optString(obj, key);
        if (raw == null) {
            return null;
        }
        try {
            LocalDate.parse(raw);
            return raw;
        } catch (DateTimeParseException e) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Invalid ISO date for '" + key + "': " + raw);
        }
    }

    private static String reqZoneId(Map<String, Object> obj, String key) {
        String raw = reqNonEmptyString(obj, key);
        try {
            ZoneId.of(raw);
            return raw;
        } catch (DateTimeException e) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Invalid time zone for '" + key + "': " + raw);
        }
    }

    private static String optHourMinute(Map<String, Object> obj, String key) {
        String raw = optString(obj, key);
        if (raw == null) {
            return null;
        }
        if (raw.length() != 5 || raw.charAt(2) != ':') {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Invalid HH:mm time for '" + key + "': " + raw);
        }
        try {
            LocalTime.parse(raw);
            return raw;
        } catch (DateTimeParseException e) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Invalid HH:mm time for '" + key + "': " + raw);
        }
    }

    private static int reqPositiveInt(Map<String, Object> obj, String key) {
        int val = reqInt(obj, key);
        if (val < 1) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be >= 1");
        }
        return val;
    }

    private static Integer optRating(Map<String, Object> obj, String key) {
        Integer val = optInt(obj, key);
        if (val != null && (val < 1 || val > 5)) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE, "Field '" + key + "' must be between 1 and 5");
        }
        return val;
    }

    private static void validateRepRange(Integer min, Integer max, String minKey, String maxKey) {
        if (min != null && max != null && min > max) {
            throw new BackupParseException(
                    Reason.INVALID_VALUE,
                    "Field '" + minKey + "' must be <= '" + maxKey + "'");
        }
    }

    private static final class JsonNumber {
        private final String literal;

        JsonNumber(String literal) {
            this.literal = literal;
        }

        int asInt(String key) {
            try {
                return Integer.parseInt(literal);
            } catch (NumberFormatException e) {
                throw new BackupParseException(
                        Reason.INVALID_VALUE, "Invalid integer for '" + key + "': " + literal);
            }
        }

        long asLong(String key) {
            try {
                return Long.parseLong(literal);
            } catch (NumberFormatException e) {
                throw new BackupParseException(
                        Reason.INVALID_VALUE, "Invalid long for '" + key + "': " + literal);
            }
        }

        double asDouble(String key) {
            try {
                double val = Double.parseDouble(literal);
                if (Double.isNaN(val) || Double.isInfinite(val)) {
                    throw new BackupParseException(
                            Reason.INVALID_VALUE, "Non-finite number for '" + key + "'");
                }
                return val;
            } catch (NumberFormatException e) {
                throw new BackupParseException(
                        Reason.INVALID_VALUE, "Invalid number for '" + key + "': " + literal);
            }
        }
    }

    private static final class JsonReader {
        private final String src;
        private final int len;
        private int pos = 0;
        private int depth = 0;

        JsonReader(String src) {
            this.src = src;
            this.len = src.length();
        }

        Object parseRoot() {
            skipWhitespace();
            if (pos >= len || src.charAt(pos) != '{') {
                throw new BackupParseException(
                        Reason.INVALID_JSON, "Backup root must be a JSON object");
            }
            Object root = readValue();
            skipWhitespace();
            if (pos != len) {
                throw new BackupParseException(
                        Reason.INVALID_JSON, "Unexpected trailing content at position " + pos);
            }
            return root;
        }

        private Object readValue() {
            skipWhitespace();
            if (pos >= len) {
                throw error("Unexpected end of JSON input");
            }
            char c = src.charAt(pos);
            return switch (c) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        yield readNumber();
                    }
                    throw error("Unexpected character '" + c + "' at position " + pos);
                }
            };
        }

        private Map<String, Object> readObject() {
            enterContainer();
            pos++; // '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (peek('}')) {
                pos++;
                depth--;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (!peek('"')) {
                    throw error("Expected object property name at position " + pos);
                }
                String key = readString();
                skipWhitespace();
                expect(':');
                Object val = readValue();
                map.put(key, val);
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                } else if (peek('}')) {
                    pos++;
                    depth--;
                    return map;
                } else {
                    throw error("Expected ',' or '}' in object at position " + pos);
                }
            }
        }

        private List<Object> readArray() {
            enterContainer();
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (peek(']')) {
                pos++;
                depth--;
                return list;
            }
            while (true) {
                list.add(readValue());
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                } else if (peek(']')) {
                    pos++;
                    depth--;
                    return list;
                } else {
                    throw error("Expected ',' or ']' in array at position " + pos);
                }
            }
        }

        private String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < len) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= len) {
                        throw error("Unterminated escape sequence");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> sb.append(readUnicodeEscape());
                        default -> throw error("Invalid escape '\\" + esc + "'");
                    }
                } else if (c < 0x20) {
                    throw error("Unescaped control character in string");
                } else {
                    sb.append(c);
                }
            }
            throw error("Unterminated string literal");
        }

        private char readUnicodeEscape() {
            if (pos + 4 > len) {
                throw error("Incomplete unicode escape");
            }
            int code = 0;
            for (int i = 0; i < 4; i++) {
                char hex = src.charAt(pos++);
                int digit = Character.digit(hex, 16);
                if (digit < 0) {
                    throw error("Invalid hex digit in unicode escape: " + hex);
                }
                code = (code << 4) | digit;
            }
            return (char) code;
        }

        private JsonNumber readNumber() {
            int start = pos;
            if (peek('-')) {
                pos++;
            }
            if (pos >= len) {
                throw error("Incomplete number");
            }
            if (src.charAt(pos) == '0') {
                pos++;
            } else if (src.charAt(pos) >= '1' && src.charAt(pos) <= '9') {
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            } else {
                throw error("Invalid number at position " + start);
            }
            if (pos < len && src.charAt(pos) == '.') {
                pos++;
                if (pos >= len || !isDigit(src.charAt(pos))) {
                    throw error("Invalid fraction in number at position " + pos);
                }
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            if (pos < len && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                pos++;
                if (pos < len && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                    pos++;
                }
                if (pos >= len || !isDigit(src.charAt(pos))) {
                    throw error("Invalid exponent in number at position " + pos);
                }
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            return new JsonNumber(src.substring(start, pos));
        }

        private Object readLiteral(String expected, Object value) {
            if (!src.startsWith(expected, pos)) {
                throw error("Unexpected token at position " + pos);
            }
            pos += expected.length();
            return value;
        }

        private void enterContainer() {
            depth++;
            if (depth > MAX_DEPTH) {
                throw error("JSON nesting depth exceeds maximum of " + MAX_DEPTH);
            }
        }

        private void skipWhitespace() {
            while (pos < len) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        private boolean peek(char c) {
            return pos < len && src.charAt(pos) == c;
        }

        private void expect(char c) {
            if (pos >= len || src.charAt(pos) != c) {
                throw error("Expected '" + c + "' at position " + pos);
            }
            pos++;
        }

        private static boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }

        private static BackupParseException error(String message) {
            return new BackupParseException(Reason.INVALID_JSON, message);
        }
    }
}
