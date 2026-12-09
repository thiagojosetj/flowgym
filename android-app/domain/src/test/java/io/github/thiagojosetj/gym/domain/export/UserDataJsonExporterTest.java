package io.github.thiagojosetj.gym.domain.export;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UserDataJsonExporterTest {

    @Test
    public void serializesCompleteSnapshotWithRfc8259EscapingAndGramsMetadata() {
        UserDataExport export = new UserDataExport(
                UserDataExport.SCHEMA_VERSION,
                1790000000000L,
                "2026-09-21",
                WeightUnit.POUND,
                "Thiago \"T\"",
                Collections.singletonList(new ExportedSetting("weight_unit", "POUND", 10L)),
                Collections.singletonList(new ExportedExercise(
                        "ex-c1", "Supino \"Autoral\"\nLinha 2", "bench\\press", null,
                        "Passo 1\tPasso 2", null, null, null,
                        TrackingType.WEIGHT_REPS, LoadBasis.PER_IMPLEMENT, 2, Laterality.BILATERAL,
                        Collections.singletonList("chest.middle"),
                        Collections.singletonList("triceps"),
                        Collections.singletonList("dumbbell"), 100L, 200L)),
                Collections.singletonList(new ExportedTemplate(
                        "tpl-1", "Push A", null, "Observação", TemplateOrigin.CREATED, null, 100L, 200L,
                        Collections.singletonList(new ExportedTemplateGroup("tg-1", "A", "SS", 90, 0)),
                        Collections.singletonList(new ExportedTemplateExercise(
                                0, "ex-c1", "Supino", "tg-1", 90, null, SideMode.COMBINED, null,
                                Collections.singletonList(new ExportedTemplateSet(0, 8, 10, 20000L, null, null, null)))))),
                Collections.singletonList(new ExportedSession(
                        "s-1", "tpl-1", "Push A", "2026-09-21", "America/Sao_Paulo",
                        1000L, 4600000L, 120000L, 5, "Ótimo treino", "r-1", "2026-09-21",
                        Collections.singletonList(new ExportedSessionGroup("sg-1", "A", "SS", 90, 0)),
                        Collections.singletonList(new ExportedSessionExercise(
                                0, "ex-c1", "Supino", "sg-1", TrackingType.WEIGHT_REPS, LoadBasis.PER_IMPLEMENT,
                                2, Laterality.BILATERAL, SideMode.COMBINED, 90, null, null, "PIR",
                                Collections.singletonList(new ExportedSetLog(
                                        1, 0, null, false, 8, 10, 20000L, null, 90,
                                        20000L, 10, null, null, null, SetStatus.COMPLETED, 2000L, "Fácil")))))),
                Collections.singletonList(new ExportedBodyMeasurement(
                        "bm-1", "2026-09-21", 1000L, "MANUAL", null, "Jejum",
                        Collections.singletonList(new ExportedBodyMetricValue("body_weight", "Peso corporal", "g", 80500.0)))),
                Collections.singletonList(new ExportedPersonalRecord(
                        "pr-1", "ex-c1", "Supino", PersonalRecordType.MAX_WEIGHT, 20000L,
                        null, 10, LoadBasis.PER_IMPLEMENT, "s-1", 2000L, true)),
                Collections.singletonList(new ExportedRoutine(
                        "r-1", "Upper / Lower", RoutineKind.CYCLE, "2026-09-21", true, true, "07:30", 15,
                        Arrays.asList(
                                new ExportedRoutineSlot(0, "tpl-1", "Push"),
                                new ExportedRoutineSlot(1, null, "Descanso")),
                        Collections.singletonList(new ExportedRoutineAdjustment(
                                "ra-1", RoutineAdjustment.Kind.SUBSTITUTE, "2026-09-21", 0, "tpl-1", "s-1", 1500L)))),
                Collections.singletonList(new ExportedGoal(
                        "g-1", GoalKind.SESSIONS_PER_WEEK, 4, "2026-09-21", null, true)),
                Collections.singletonList(new ExportedAchievement(
                        "EXP_SESSIONS", "Consistente", 1, "Bronze", 2000L, "s-1")));

        String json = UserDataJsonExporter.toJson(export);

        assertTrue(json.contains("\"schemaVersion\": 1"));
        assertTrue(json.contains("\"weight\": \"grams\""));
        assertTrue(json.contains("\"displayWeightUnit\": \"POUND\""));
        assertTrue(json.contains("\"displayName\": \"Thiago \\\"T\\\"\""));
        assertTrue(json.contains("\"name\": \"Supino \\\"Autoral\\\"\\nLinha 2\""));
        assertTrue(json.contains("\"aliases\": \"bench\\\\press\""));
        assertTrue(json.contains("\"instructions\": \"Passo 1\\tPasso 2\""));
        assertTrue(json.contains("\"loadBasis\": \"PER_IMPLEMENT\""));
        assertTrue(json.contains("\"weightGrams\": 20000"));
        assertTrue(json.contains("\"metricCode\": \"body_weight\""));
        assertTrue(json.contains("\"definitionCode\": \"EXP_SESSIONS\""));
        assertFalse(export.summary().isEmpty());
        assertEquals(1, export.summary().completedSessionsCount());
    }

    @Test
    public void buildsReadableExportFilenamesAndHandlesEmptyExport() {
        LocalDate date = LocalDate.of(2026, 9, 21);
        assertEquals("flowgym-backup-2026-09-21.json", ExportFilename.jsonBackup(date));
        assertEquals("flowgym-historico-2026-09-21.csv", ExportFilename.csvHistory(date));

        UserDataExport empty = new UserDataExport(
                1, 0L, "2026-09-21", WeightUnit.KILOGRAM, null,
                null, null, null, null, null, null, null, null, null);
        assertTrue(empty.summary().isEmpty());
        String json = UserDataJsonExporter.toJson(empty);
        assertTrue(json.contains("\"displayName\": null"));
        assertTrue(json.contains("\"completedSessions\": []"));
    }
}
