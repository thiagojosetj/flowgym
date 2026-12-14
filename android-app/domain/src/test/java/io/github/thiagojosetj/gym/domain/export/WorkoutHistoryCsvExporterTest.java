package io.github.thiagojosetj.gym.domain.export;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSession;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSessionExercise;
import io.github.thiagojosetj.gym.domain.export.UserDataExport.ExportedSetLog;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.SetStatus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class WorkoutHistoryCsvExporterTest {

    @Test
    public void formatsRfc4180RowsWithWeightConversionDropStagesAndFormulaNeutralization() {
        ExportedSession session = new ExportedSession(
                "s-1", "tpl-1", "=HYPERLINK(\"http://evil\",\"Push, A\")",
                "2026-09-21", "America/Sao_Paulo",
                1000L, 4000L, 0L, 5, null, null, null,
                Collections.emptyList(),
                Collections.singletonList(new ExportedSessionExercise(
                        0, "ex-1", "Supino \"Reto\"", null,
                        TrackingType.WEIGHT_REPS, LoadBasis.PER_IMPLEMENT, 2,
                        Laterality.BILATERAL, SideMode.COMBINED, 90, null, null, null,
                        Arrays.asList(
                                new ExportedSetLog(
                                        1, 0, "D", false, 8, 10, 20000L, null, 90,
                                        20000L, 10, null, null, null, SetStatus.COMPLETED, 2000L,
                                        "+cmd|calc\nlinha2"),
                                new ExportedSetLog(
                                        1, 1, "D", false, null, null, null, null, 0,
                                        15000L, 8, null, null, null, SetStatus.COMPLETED, 2500L,
                                        "@SUM(A1)")))));

        String csvKg = WorkoutHistoryCsvExporter.toCsv(Collections.singletonList(session), WeightUnit.KILOGRAM);
        String[] lines = csvKg.split("\r\n");
        assertEquals(3, lines.length);
        assertTrue(lines[0].startsWith("local_date,time_zone,session_name,exercise_name,"));
        assertTrue(csvKg.contains("\"'=HYPERLINK(\"\"http://evil\"\",\"\"Push, A\"\")\""));
        assertTrue(csvKg.contains("\"Supino \"\"Reto\"\"\""));
        assertTrue(csvKg.contains(",1,0,D,false,20000,20,kg,10,,,,COMPLETED,\"'+cmd|calc\nlinha2\""));
        assertTrue(csvKg.contains(",1,1,D,false,15000,15,kg,8,,,,COMPLETED,'@SUM(A1)"));

        String csvLb = WorkoutHistoryCsvExporter.toCsv(Collections.singletonList(session), WeightUnit.POUND);
        assertTrue(csvLb.contains(",20000,44.09,lb,"));
    }

    @Test
    public void emptySessionsWritesHeaderOnly() {
        String csv = WorkoutHistoryCsvExporter.toCsv(Collections.emptyList(), WeightUnit.KILOGRAM);
        assertEquals("local_date,time_zone,session_name,exercise_name,tracking_type,load_basis,"
                + "implement_count,side_mode,set_number,drop_stage,technique_code,is_warmup,"
                + "weight_g,weight_display,weight_unit,reps,reps_left,reps_right,duration_s,"
                + "status,notes\r\n", csv);
    }

    @Test
    public void neutralizesWhitespacePrefixedAndNewlineLeadingFormulasInWorkoutCsv() {
        ExportedSession session = new ExportedSession(
                "s-2", "tpl-2", "  +1+1",
                "2026-09-21", "America/Sao_Paulo",
                1000L, 4000L, 0L, null, null, null, null,
                Collections.emptyList(),
                Collections.singletonList(new ExportedSessionExercise(
                        0, "ex-1", "Supino", null,
                        TrackingType.WEIGHT_REPS, LoadBasis.TOTAL, 1,
                        Laterality.BILATERAL, SideMode.COMBINED, 90, null, null, null,
                        Collections.singletonList(new ExportedSetLog(
                                1, 0, null, false, 8, 10, 20000L, null, 90,
                                20000L, 10, null, null, null, SetStatus.COMPLETED, 2000L,
                                "\n@SUM(A1)")))));

        String csv = WorkoutHistoryCsvExporter.toCsv(Collections.singletonList(session), WeightUnit.KILOGRAM);
        assertTrue(csv.contains("2026-09-21,America/Sao_Paulo,'  +1+1,Supino,"));
        assertTrue(csv.contains(",COMPLETED,\"'\n@SUM(A1)\"\r\n"));
    }
}
