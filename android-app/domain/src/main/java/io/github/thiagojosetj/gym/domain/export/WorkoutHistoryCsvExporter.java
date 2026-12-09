package io.github.thiagojosetj.gym.domain.export;

import java.util.List;
import java.util.Locale;

import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSession;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSessionExercise;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSetLog;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;

/**
 * Pure Java RFC 4180 CSV exporter for completed workout set history (ADR-0050, 0 dependencies).
 *
 * <p>Preserves exact integer grams ({@code weight_g}) alongside the user's configured display unit
 * ({@code weight_display}, {@code weight_unit}), and neutralizes spreadsheet formula-injection
 * prefixes ({@code =}, {@code +}, {@code -}, {@code @}, {@code \t}, {@code \r}) on text cells.
 * Compatible with Android API 28+ without core library desugaring.
 */
public final class WorkoutHistoryCsvExporter {

    private static final String HEADER = "local_date,time_zone,session_name,exercise_name,"
            + "tracking_type,load_basis,implement_count,side_mode,set_number,drop_stage,"
            + "technique_code,is_warmup,weight_g,weight_display,weight_unit,reps,reps_left,"
            + "reps_right,duration_s,status,notes";

    private WorkoutHistoryCsvExporter() {
    }

    public static String toCsv(List<ExportedSession> sessions, WeightUnit displayUnit) {
        WeightUnit unit = displayUnit == null ? WeightUnit.KILOGRAM : displayUnit;
        StringBuilder sb = new StringBuilder(512);
        sb.append(HEADER).append("\r\n");
        if (sessions == null || sessions.isEmpty()) {
            return sb.toString();
        }
        for (ExportedSession session : sessions) {
            for (ExportedSessionExercise exercise : session.exercises()) {
                for (ExportedSetLog set : exercise.sets()) {
                    appendRow(sb, session, exercise, set, unit);
                }
            }
        }
        return sb.toString();
    }

    private static void appendRow(
            StringBuilder sb,
            ExportedSession session,
            ExportedSessionExercise exercise,
            ExportedSetLog set,
            WeightUnit unit) {
        appendText(sb, session.localDate());
        sb.append(',');
        appendText(sb, session.timeZone());
        sb.append(',');
        appendText(sb, session.name());
        sb.append(',');
        appendText(sb, exercise.exerciseName());
        sb.append(',');
        appendText(sb, enumName(exercise.trackingType()));
        sb.append(',');
        appendText(sb, enumName(exercise.loadBasis()));
        sb.append(',');
        sb.append(exercise.implementCount());
        sb.append(',');
        appendText(sb, enumName(exercise.sideMode()));
        sb.append(',');
        sb.append(set.setNumber());
        sb.append(',');
        sb.append(set.dropStage());
        sb.append(',');
        appendText(sb, set.techniqueCode());
        sb.append(',');
        sb.append(set.isWarmup());
        sb.append(',');
        appendNullableNumber(sb, set.weightGrams());
        sb.append(',');
        appendDisplayWeight(sb, set.weightGrams(), unit);
        sb.append(',');
        appendText(sb, set.weightGrams() == null ? "" : unit.symbol());
        sb.append(',');
        appendNullableNumber(sb, set.reps());
        sb.append(',');
        appendNullableNumber(sb, set.repsLeft());
        sb.append(',');
        appendNullableNumber(sb, set.repsRight());
        sb.append(',');
        appendNullableNumber(sb, set.durationSeconds());
        sb.append(',');
        appendText(sb, enumName(set.status()));
        sb.append(',');
        appendText(sb, set.notes());
        sb.append("\r\n");
    }

    private static void appendDisplayWeight(StringBuilder sb, Long grams, WeightUnit unit) {
        if (grams == null) {
            return;
        }
        double converted = unit.fromGrams(grams);
        String formatted = String.format(Locale.ROOT, "%.2f", converted);
        if (formatted.indexOf('.') >= 0) {
            int end = formatted.length();
            while (end > 0 && formatted.charAt(end - 1) == '0') {
                end--;
            }
            if (end > 0 && formatted.charAt(end - 1) == '.') {
                end--;
            }
            formatted = formatted.substring(0, end);
        }
        sb.append(formatted);
    }

    private static void appendNullableNumber(StringBuilder sb, Number value) {
        if (value != null) {
            sb.append(value);
        }
    }

    private static void appendText(StringBuilder sb, String raw) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        String safe = neutralizeFormula(raw);
        boolean needsQuotes = false;
        for (int i = 0; i < safe.length(); i++) {
            char ch = safe.charAt(i);
            if (ch == ',' || ch == '"' || ch == '\n' || ch == '\r') {
                needsQuotes = true;
                break;
            }
        }
        if (!needsQuotes) {
            sb.append(safe);
            return;
        }
        sb.append('"');
        for (int i = 0; i < safe.length(); i++) {
            char ch = safe.charAt(i);
            if (ch == '"') {
                sb.append("\"\"");
            } else {
                sb.append(ch);
            }
        }
        sb.append('"');
    }

    private static String neutralizeFormula(String value) {
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@'
                || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private static String enumName(Enum<?> value) {
        return value == null ? "" : value.name();
    }
}
