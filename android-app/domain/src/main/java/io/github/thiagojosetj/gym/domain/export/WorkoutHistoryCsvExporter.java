package io.github.thiagojosetj.gym.domain.export;

import java.util.List;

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
        CsvCells.appendText(sb, session.localDate());
        sb.append(',');
        CsvCells.appendText(sb, session.timeZone());
        sb.append(',');
        CsvCells.appendText(sb, session.name());
        sb.append(',');
        CsvCells.appendText(sb, exercise.exerciseName());
        sb.append(',');
        CsvCells.appendText(sb, CsvCells.enumName(exercise.trackingType()));
        sb.append(',');
        CsvCells.appendText(sb, CsvCells.enumName(exercise.loadBasis()));
        sb.append(',');
        sb.append(exercise.implementCount());
        sb.append(',');
        CsvCells.appendText(sb, CsvCells.enumName(exercise.sideMode()));
        sb.append(',');
        sb.append(set.setNumber());
        sb.append(',');
        sb.append(set.dropStage());
        sb.append(',');
        CsvCells.appendText(sb, set.techniqueCode());
        sb.append(',');
        sb.append(set.isWarmup());
        sb.append(',');
        CsvCells.appendNullableNumber(sb, set.weightGrams());
        sb.append(',');
        CsvCells.appendDisplayWeight(sb, set.weightGrams(), unit);
        sb.append(',');
        CsvCells.appendText(sb, set.weightGrams() == null ? "" : unit.symbol());
        sb.append(',');
        CsvCells.appendNullableNumber(sb, set.reps());
        sb.append(',');
        CsvCells.appendNullableNumber(sb, set.repsLeft());
        sb.append(',');
        CsvCells.appendNullableNumber(sb, set.repsRight());
        sb.append(',');
        CsvCells.appendNullableNumber(sb, set.durationSeconds());
        sb.append(',');
        CsvCells.appendText(sb, CsvCells.enumName(set.status()));
        sb.append(',');
        CsvCells.appendText(sb, set.notes());
        sb.append("\r\n");
    }
}
