package io.github.thiagojosetj.gym.domain.export;

import java.util.List;
import java.util.Locale;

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

/**
 * Pure Java RFC 8259 JSON serializer for {@link UserDataExport} (ADR-0050, 0 dependencies).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public final class UserDataJsonExporter {

    private UserDataJsonExporter() {
    }

    public static String toJson(UserDataExport export) {
        if (export == null) {
            throw new IllegalArgumentException("export must not be null");
        }
        JsonWriter w = new JsonWriter();
        w.beginObject();
        w.field("schemaVersion", export.schemaVersion());
        w.field("exportedAtEpochMs", export.exportedAtEpochMs());
        w.field("exportedOnLocalDate", export.exportedOnLocalDate());
        w.field("displayWeightUnit", export.displayWeightUnit().name());
        w.field("displayName", export.displayName());

        w.name("units");
        w.beginObject();
        w.field("weight", "grams");
        w.field("duration", "seconds");
        w.field("timestamps", "epoch_ms_utc");
        w.endObject();

        writeArray(w, "settings", export.settings(), UserDataJsonExporter::writeSetting);
        writeArray(w, "customExercises", export.customExercises(), UserDataJsonExporter::writeExercise);
        writeArray(w, "templates", export.templates(), UserDataJsonExporter::writeTemplate);
        writeArray(w, "completedSessions", export.completedSessions(), UserDataJsonExporter::writeSession);
        writeArray(w, "bodyMeasurements", export.bodyMeasurements(), UserDataJsonExporter::writeBodyMeasurement);
        writeArray(w, "personalRecords", export.personalRecords(), UserDataJsonExporter::writePersonalRecord);
        writeArray(w, "routines", export.routines(), UserDataJsonExporter::writeRoutine);
        writeArray(w, "goals", export.goals(), UserDataJsonExporter::writeGoal);
        writeArray(w, "achievements", export.achievements(), UserDataJsonExporter::writeAchievement);
        w.endObject();
        w.newline();
        return w.toString();
    }

    private static void writeSetting(JsonWriter w, ExportedSetting s) {
        w.beginObject();
        w.field("key", s.key());
        w.field("value", s.value());
        w.field("updatedAtMs", s.updatedAtMs());
        w.endObject();
    }

    private static void writeExercise(JsonWriter w, ExportedExercise e) {
        w.beginObject();
        w.field("id", e.id());
        w.field("name", e.name());
        w.field("aliases", e.aliases());
        w.field("description", e.description());
        w.field("instructions", e.instructions());
        w.field("tips", e.tips());
        w.field("commonMistakes", e.commonMistakes());
        w.field("notes", e.notes());
        w.field("trackingType", enumName(e.trackingType()));
        w.field("loadBasis", enumName(e.loadBasis()));
        w.field("implementCount", e.implementCount());
        w.field("laterality", enumName(e.laterality()));
        writeStringArray(w, "primaryMuscleCodes", e.primaryMuscleCodes());
        writeStringArray(w, "secondaryMuscleCodes", e.secondaryMuscleCodes());
        writeStringArray(w, "equipmentCodes", e.equipmentCodes());
        w.field("createdAtMs", e.createdAtMs());
        w.field("updatedAtMs", e.updatedAtMs());
        w.endObject();
    }

    private static void writeTemplate(JsonWriter w, ExportedTemplate t) {
        w.beginObject();
        w.field("id", t.id());
        w.field("name", t.name());
        w.field("description", t.description());
        w.field("notes", t.notes());
        w.field("origin", enumName(t.origin()));
        w.field("archivedAtMs", t.archivedAtMs());
        w.field("createdAtMs", t.createdAtMs());
        w.field("updatedAtMs", t.updatedAtMs());
        writeArray(w, "groups", t.groups(), UserDataJsonExporter::writeTemplateGroup);
        writeArray(w, "exercises", t.exercises(), UserDataJsonExporter::writeTemplateExercise);
        w.endObject();
    }

    private static void writeTemplateGroup(JsonWriter w, ExportedTemplateGroup g) {
        w.beginObject();
        w.field("id", g.id());
        w.field("label", g.label());
        w.field("techniqueCode", g.techniqueCode());
        w.field("restAfterRoundSeconds", g.restAfterRoundSeconds());
        w.field("position", g.position());
        w.endObject();
    }

    private static void writeTemplateExercise(JsonWriter w, ExportedTemplateExercise te) {
        w.beginObject();
        w.field("position", te.position());
        w.field("exerciseId", te.exerciseId());
        w.field("exerciseName", te.exerciseName());
        w.field("groupId", te.groupId());
        w.field("restSeconds", te.restSeconds());
        w.field("notes", te.notes());
        w.field("sideMode", enumName(te.sideMode()));
        w.field("techniqueCode", te.techniqueCode());
        writeArray(w, "sets", te.sets(), UserDataJsonExporter::writeTemplateSet);
        w.endObject();
    }

    private static void writeTemplateSet(JsonWriter w, ExportedTemplateSet ts) {
        w.beginObject();
        w.field("position", ts.position());
        w.field("targetRepsMin", ts.targetRepsMin());
        w.field("targetRepsMax", ts.targetRepsMax());
        w.field("targetWeightGrams", ts.targetWeightGrams());
        w.field("targetDurationSeconds", ts.targetDurationSeconds());
        w.field("restSeconds", ts.restSeconds());
        w.field("techniqueCode", ts.techniqueCode());
        w.endObject();
    }

    private static void writeSession(JsonWriter w, ExportedSession s) {
        w.beginObject();
        w.field("id", s.id());
        w.field("templateId", s.templateId());
        w.field("name", s.name());
        w.field("localDate", s.localDate());
        w.field("timeZone", s.timeZone());
        w.field("startedAtMs", s.startedAtMs());
        w.field("endedAtMs", s.endedAtMs());
        w.field("totalPausedMs", s.totalPausedMs());
        w.field("rating", s.rating());
        w.field("notes", s.notes());
        w.field("routineId", s.routineId());
        w.field("routineDate", s.routineDate());
        writeArray(w, "groups", s.groups(), UserDataJsonExporter::writeSessionGroup);
        writeArray(w, "exercises", s.exercises(), UserDataJsonExporter::writeSessionExercise);
        w.endObject();
    }

    private static void writeSessionGroup(JsonWriter w, ExportedSessionGroup g) {
        w.beginObject();
        w.field("id", g.id());
        w.field("label", g.label());
        w.field("techniqueCode", g.techniqueCode());
        w.field("restAfterRoundSeconds", g.restAfterRoundSeconds());
        w.field("position", g.position());
        w.endObject();
    }

    private static void writeSessionExercise(JsonWriter w, ExportedSessionExercise se) {
        w.beginObject();
        w.field("position", se.position());
        w.field("exerciseId", se.exerciseId());
        w.field("exerciseName", se.exerciseName());
        w.field("groupId", se.groupId());
        w.field("trackingType", enumName(se.trackingType()));
        w.field("loadBasis", enumName(se.loadBasis()));
        w.field("implementCount", se.implementCount());
        w.field("laterality", enumName(se.laterality()));
        w.field("sideMode", enumName(se.sideMode()));
        w.field("restSeconds", se.restSeconds());
        w.field("permanentNotes", se.permanentNotes());
        w.field("notes", se.notes());
        w.field("techniqueCode", se.techniqueCode());
        writeArray(w, "sets", se.sets(), UserDataJsonExporter::writeSetLog);
        w.endObject();
    }

    private static void writeSetLog(JsonWriter w, ExportedSetLog sl) {
        w.beginObject();
        w.field("setNumber", sl.setNumber());
        w.field("dropStage", sl.dropStage());
        w.field("techniqueCode", sl.techniqueCode());
        w.field("isWarmup", sl.isWarmup());
        w.field("plannedRepsMin", sl.plannedRepsMin());
        w.field("plannedRepsMax", sl.plannedRepsMax());
        w.field("plannedWeightGrams", sl.plannedWeightGrams());
        w.field("plannedDurationSeconds", sl.plannedDurationSeconds());
        w.field("plannedRestSeconds", sl.plannedRestSeconds());
        w.field("weightGrams", sl.weightGrams());
        w.field("reps", sl.reps());
        w.field("repsLeft", sl.repsLeft());
        w.field("repsRight", sl.repsRight());
        w.field("durationSeconds", sl.durationSeconds());
        w.field("status", enumName(sl.status()));
        w.field("completedAtMs", sl.completedAtMs());
        w.field("notes", sl.notes());
        w.endObject();
    }

    private static void writeBodyMeasurement(JsonWriter w, ExportedBodyMeasurement m) {
        w.beginObject();
        w.field("id", m.id());
        w.field("localDate", m.localDate());
        w.field("measuredAtMs", m.measuredAtMs());
        w.field("source", m.source());
        w.field("deviceName", m.deviceName());
        w.field("notes", m.notes());
        writeArray(w, "values", m.values(), UserDataJsonExporter::writeBodyMetricValue);
        w.endObject();
    }

    private static void writeBodyMetricValue(JsonWriter w, ExportedBodyMetricValue v) {
        w.beginObject();
        w.field("metricCode", v.metricCode());
        w.field("metricName", v.metricName());
        w.field("unit", v.unit());
        w.field("value", v.value());
        w.endObject();
    }

    private static void writePersonalRecord(JsonWriter w, ExportedPersonalRecord pr) {
        w.beginObject();
        w.field("id", pr.id());
        w.field("exerciseId", pr.exerciseId());
        w.field("exerciseName", pr.exerciseName());
        w.field("recordType", enumName(pr.recordType()));
        w.field("value", pr.value());
        w.field("weightGrams", pr.weightGrams());
        w.field("reps", pr.reps());
        w.field("loadBasis", enumName(pr.loadBasis()));
        w.field("sessionId", pr.sessionId());
        w.field("achievedAtMs", pr.achievedAtMs());
        w.field("isBaseline", pr.isBaseline());
        w.endObject();
    }

    private static void writeRoutine(JsonWriter w, ExportedRoutine r) {
        w.beginObject();
        w.field("id", r.id());
        w.field("name", r.name());
        w.field("kind", enumName(r.kind()));
        w.field("anchorDate", r.anchorDate());
        w.field("isActive", r.isActive());
        w.field("reminderEnabled", r.reminderEnabled());
        w.field("reminderTime", r.reminderTime());
        w.field("reminderLeadMinutes", r.reminderLeadMinutes());
        writeArray(w, "slots", r.slots(), UserDataJsonExporter::writeRoutineSlot);
        writeArray(w, "adjustments", r.adjustments(), UserDataJsonExporter::writeRoutineAdjustment);
        w.endObject();
    }

    private static void writeRoutineSlot(JsonWriter w, ExportedRoutineSlot slot) {
        w.beginObject();
        w.field("dayIndex", slot.dayIndex());
        w.field("templateId", slot.templateId());
        w.field("label", slot.label());
        w.endObject();
    }

    private static void writeRoutineAdjustment(JsonWriter w, ExportedRoutineAdjustment adj) {
        w.beginObject();
        w.field("id", adj.id());
        w.field("kind", enumName(adj.kind()));
        w.field("effectiveDate", adj.effectiveDate());
        w.field("days", adj.days());
        w.field("templateId", adj.templateId());
        w.field("sessionId", adj.sessionId());
        w.field("createdAtMs", adj.createdAtMs());
        w.endObject();
    }

    private static void writeGoal(JsonWriter w, ExportedGoal g) {
        w.beginObject();
        w.field("id", g.id());
        w.field("kind", enumName(g.kind()));
        w.field("target", g.target());
        w.field("startsOn", g.startsOn());
        w.field("endsOn", g.endsOn());
        w.field("isActive", g.isActive());
        w.endObject();
    }

    private static void writeAchievement(JsonWriter w, ExportedAchievement a) {
        w.beginObject();
        w.field("definitionCode", a.definitionCode());
        w.field("definitionName", a.definitionName());
        w.field("tierLevel", a.tierLevel());
        w.field("tierName", a.tierName());
        w.field("unlockedAtMs", a.unlockedAtMs());
        w.field("sessionId", a.sessionId());
        w.endObject();
    }

    private interface ItemWriter<T> {
        void write(JsonWriter w, T item);
    }

    private static <T> void writeArray(JsonWriter w, String fieldName, List<T> items, ItemWriter<T> writer) {
        w.name(fieldName);
        w.beginArray();
        for (T item : items) {
            w.beforeArrayItem();
            writer.write(w, item);
        }
        w.endArray();
    }

    private static void writeStringArray(JsonWriter w, String fieldName, List<String> items) {
        w.name(fieldName);
        w.beginArray();
        for (String item : items) {
            w.beforeArrayItem();
            w.stringValue(item);
        }
        w.endArray();
    }

    private static String enumName(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static final class JsonWriter {
        private final StringBuilder sb = new StringBuilder(1024);
        private final int[] stack = new int[32];
        private final boolean[] hasItems = new boolean[32];
        private int depth = 0;

        void beginObject() {
            sb.append('{');
            stack[depth] = 1;
            hasItems[depth] = false;
            depth++;
        }

        void endObject() {
            depth--;
            if (hasItems[depth]) {
                sb.append('\n');
                indent();
            }
            sb.append('}');
        }

        void beginArray() {
            sb.append('[');
            stack[depth] = 2;
            hasItems[depth] = false;
            depth++;
        }

        void endArray() {
            depth--;
            if (hasItems[depth]) {
                sb.append('\n');
                indent();
            }
            sb.append(']');
        }

        void beforeArrayItem() {
            int parent = depth - 1;
            if (hasItems[parent]) {
                sb.append(',');
            }
            sb.append('\n');
            indent();
            hasItems[parent] = true;
        }

        void name(String key) {
            int parent = depth - 1;
            if (hasItems[parent]) {
                sb.append(',');
            }
            sb.append('\n');
            indent();
            appendEscaped(key);
            sb.append(": ");
            hasItems[parent] = true;
        }

        void field(String key, String value) {
            name(key);
            stringValue(value);
        }

        void field(String key, int value) {
            name(key);
            sb.append(value);
        }

        void field(String key, long value) {
            name(key);
            sb.append(value);
        }

        void field(String key, boolean value) {
            name(key);
            sb.append(value);
        }

        void field(String key, Integer value) {
            name(key);
            sb.append(value == null ? "null" : value.toString());
        }

        void field(String key, Long value) {
            name(key);
            sb.append(value == null ? "null" : value.toString());
        }

        void field(String key, double value) {
            name(key);
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                sb.append("null");
            } else {
                sb.append(value);
            }
        }

        void stringValue(String value) {
            if (value == null) {
                sb.append("null");
            } else {
                appendEscaped(value);
            }
        }

        private void indent() {
            for (int i = 0; i < depth; i++) {
                sb.append("  ");
            }
        }

        private void appendEscaped(String raw) {
            sb.append('"');
            for (int i = 0; i < raw.length(); i++) {
                char ch = raw.charAt(i);
                switch (ch) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\b':
                        sb.append("\\b");
                        break;
                    case '\f':
                        sb.append("\\f");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        if (ch < 0x20) {
                            sb.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
                        } else {
                            sb.append(ch);
                        }
                        break;
                }
            }
            sb.append('"');
        }

        void newline() {
            sb.append('\n');
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }
}
