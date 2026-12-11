package io.github.thiagojosetj.gym.domain.export;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class UserDataJsonParserTest {

    @Test
    public void roundTripsCompleteUserDataExportIncludingEscapesAndDropSets() {
        UserDataExport original = new UserDataExport(
                UserDataExport.SCHEMA_VERSION,
                1_790_000_000_000L,
                "2026-09-21",
                WeightUnit.POUND,
                "Thiago \"Fit\"\nJosé",
                list(new ExportedSetting("weight_unit", "POUND", 1000L)),
                list(new ExportedExercise(
                        "ex-custom-1",
                        "Remada \"Especial\"\tUnilateral",
                        "row, puxada",
                        "Linha 1\nLinha 2 \\ barra",
                        "Segure firme",
                        "Controle excêntrica",
                        "Não balance o tronco",
                        "Banco 30°",
                        TrackingType.WEIGHT_REPS,
                        LoadBasis.PER_IMPLEMENT,
                        2,
                        Laterality.UNILATERAL,
                        list("back.lats"),
                        list("biceps"),
                        list("dumbbell"),
                        100L,
                        200L)),
                list(new ExportedTemplate(
                        "tpl-1",
                        "Upper A",
                        "Peito & costas",
                        "Observação",
                        TemplateOrigin.CREATED,
                        null,
                        300L,
                        400L,
                        list(new ExportedTemplateGroup("tg-1", "A", "SS", 90, 0)),
                        list(new ExportedTemplateExercise(
                                0,
                                "ex-custom-1",
                                "Remada \"Especial\"\tUnilateral",
                                "tg-1",
                                90,
                                "Manter escápula",
                                SideMode.PER_SIDE,
                                "PIR",
                                Collections.singletonList(new ExportedTemplateSet(0, 8, 12, 20000L, null, 90, "DS")))))),
                list(new ExportedSession(
                        "sess-1",
                        "tpl-1",
                        "Upper A",
                        "2026-09-21",
                        "America/Sao_Paulo",
                        1000L,
                        4000L,
                        300_000L,
                        5,
                        "Ótimo treino!",
                        "rout-1",
                        "2026-09-21",
                        list(new ExportedSessionGroup("sg-1", "A", "SS", 90, 0)),
                        list(new ExportedSessionExercise(
                                0,
                                "ex-custom-1",
                                "Remada \"Especial\"\tUnilateral",
                                "sg-1",
                                TrackingType.WEIGHT_REPS,
                                LoadBasis.PER_IMPLEMENT,
                                2,
                                Laterality.UNILATERAL,
                                SideMode.PER_SIDE,
                                90,
                                "Banco 30°",
                                "Foco máximo",
                                "PIR",
                                Arrays.asList(
                                        new ExportedSetLog(1, 0, "DS", false, 8, 10, 20000L, null, 90,
                                                22000L, null, 10, 9, null, SetStatus.COMPLETED, 2000L, "Pesado"),
                                        new ExportedSetLog(1, 1, "DS", false, 8, 10, 20000L, null, 0,
                                                16000L, null, 8, 8, null, SetStatus.COMPLETED, 2100L, null)))))),
                list(new ExportedBodyMeasurement(
                        "bm-1",
                        "2026-09-21",
                        5000L,
                        "MANUAL",
                        "Balança Bio",
                        "Em jejum",
                        Arrays.asList(
                                new ExportedBodyMetricValue("body_weight", "Peso corporal", "g", 81250.5),
                                new ExportedBodyMetricValue("body_fat_pct", "Gordura corporal", "%", 14.2)))),
                list(new ExportedPersonalRecord(
                        "pr-1",
                        "ex-custom-1",
                        "Remada",
                        PersonalRecordType.MAX_WEIGHT,
                        22000L,
                        null,
                        10,
                        LoadBasis.PER_IMPLEMENT,
                        "sess-1",
                        2000L,
                        true)),
                list(new ExportedRoutine(
                        "rout-1",
                        "Upper / Lower",
                        RoutineKind.CYCLE,
                        "2026-09-21",
                        true,
                        true,
                        "07:30",
                        15,
                        list(new ExportedRoutineSlot(0, "tpl-1", "Upper")),
                        list(new ExportedRoutineAdjustment(
                                "adj-1",
                                RoutineAdjustment.Kind.SUBSTITUTE,
                                "2026-09-21",
                                0,
                                "tpl-1",
                                "sess-1",
                                1500L)))),
                list(new ExportedGoal("goal-1", GoalKind.SESSIONS_PER_WEEK, 4, "2026-09-21", null, true)),
                list(new ExportedAchievement("EXP_SESSIONS", "Consistente", 1, "Bronze", 4100L, "sess-1")));

        String json = UserDataJsonExporter.toJson(original);
        UserDataExport parsed = UserDataJsonParser.parse(json);

        assertEquals(original, parsed);
    }

    @Test
    public void rejectsUnsupportedSchemaVersion() {
        String json = "{\"schemaVersion\": 99, \"exportedOnLocalDate\": \"2026-09-21\"}";
        BackupParseException ex = assertThrows(
                BackupParseException.class, () -> UserDataJsonParser.parse(json));
        assertEquals(Reason.UNSUPPORTED_SCHEMA, ex.reason());
    }

    @Test
    public void rejectsMalformedTrailingOrTooDeepJson() {
        BackupParseException truncated = assertThrows(
                BackupParseException.class, () -> UserDataJsonParser.parse("{\"schemaVersion\": 1"));
        assertEquals(Reason.INVALID_JSON, truncated.reason());

        BackupParseException trailing = assertThrows(
                BackupParseException.class,
                () -> UserDataJsonParser.parse("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\"} garbage"));
        assertEquals(Reason.INVALID_JSON, trailing.reason());

        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            deep.append("{\"a\":");
        }
        deep.append("1");
        for (int i = 0; i < 40; i++) {
            deep.append("}");
        }
        BackupParseException tooDeep = assertThrows(
                BackupParseException.class, () -> UserDataJsonParser.parse(deep.toString()));
        assertEquals(Reason.INVALID_JSON, tooDeep.reason());
    }

    @Test
    public void rejectsMissingRequiredFieldAndInvalidEnumValue() {
        BackupParseException missingDate = assertThrows(
                BackupParseException.class,
                () -> UserDataJsonParser.parse("{\"schemaVersion\": 1}"));
        assertEquals(Reason.MISSING_REQUIRED_FIELD, missingDate.reason());

        String badUnit = "{\"schemaVersion\": 1, \"exportedOnLocalDate\": \"2026-09-21\","
                + "\"displayWeightUnit\": \"STONE\"}";
        BackupParseException invalidEnum = assertThrows(
                BackupParseException.class, () -> UserDataJsonParser.parse(badUnit));
        assertEquals(Reason.INVALID_VALUE, invalidEnum.reason());
    }

    @Test
    public void rejectsBackupsExceedingMaxByteLimit() {
        char[] chars = new char[UserDataJsonParser.MAX_JSON_BYTES + 16];
        Arrays.fill(chars, ' ');
        BackupParseException tooLarge = assertThrows(
                BackupParseException.class, () -> UserDataJsonParser.parse(new String(chars)));
        assertEquals(Reason.FILE_TOO_LARGE, tooLarge.reason());
    }

    @Test
    public void rejectsMalformedIsoDatesInRootSessionBodyMeasurementRoutineAndGoal() {
        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-99-99\"}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"completedSessions\":[{\"id\":\"s1\",\"name\":\"Push\",\"localDate\":\"21/09/2026\","
                + "\"timeZone\":\"UTC\",\"startedAtMs\":1000}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"bodyMeasurements\":[{\"id\":\"b1\",\"localDate\":\"not-a-date\","
                + "\"measuredAtMs\":1000,\"source\":\"MANUAL\"}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"routines\":[{\"id\":\"r1\",\"name\":\"Ciclo\",\"kind\":\"CYCLE\","
                + "\"anchorDate\":\"2026-02-30\"}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"goals\":[{\"id\":\"g1\",\"kind\":\"SESSIONS_PER_WEEK\",\"target\":4,"
                + "\"startsOn\":\"2026-09-21\",\"endsOn\":\"2026-09-01\"}]}");
    }

    @Test
    public void rejectsInvalidTimeZoneReminderTimeAndOutOfRangeValues() {
        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"completedSessions\":[{\"id\":\"s1\",\"name\":\"Push\",\"localDate\":\"2026-09-21\","
                + "\"timeZone\":\"Mars/Phobos\",\"startedAtMs\":1000}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"completedSessions\":[{\"id\":\"s1\",\"name\":\"Push\",\"localDate\":\"2026-09-21\","
                + "\"timeZone\":\"UTC\",\"startedAtMs\":1000,\"rating\":0}]}");
        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"completedSessions\":[{\"id\":\"s1\",\"name\":\"Push\",\"localDate\":\"2026-09-21\","
                + "\"timeZone\":\"UTC\",\"startedAtMs\":1000,\"rating\":6}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"completedSessions\":[{\"id\":\"s1\",\"name\":\"Push\",\"localDate\":\"2026-09-21\","
                + "\"timeZone\":\"UTC\",\"startedAtMs\":1000,\"totalPausedMs\":-1}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"routines\":[{\"id\":\"r1\",\"name\":\"Ciclo\",\"kind\":\"CYCLE\","
                + "\"anchorDate\":\"2026-09-21\",\"reminderTime\":\"25:00\"}]}");
        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"routines\":[{\"id\":\"r1\",\"name\":\"Ciclo\",\"kind\":\"CYCLE\","
                + "\"anchorDate\":\"2026-09-21\",\"reminderTime\":\"7:30\"}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"templates\":[{\"id\":\"t1\",\"name\":\"Push\",\"exercises\":[{\"exerciseId\":\"ex1\","
                + "\"sets\":[{\"targetRepsMin\":12,\"targetRepsMax\":8}]}]}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"customExercises\":[{\"id\":\"ex1\",\"name\":\"Rosca\",\"trackingType\":\"WEIGHT_REPS\","
                + "\"loadBasis\":\"TOTAL\",\"implementCount\":0,\"laterality\":\"BILATERAL\"}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"goals\":[{\"id\":\"g1\",\"kind\":\"SESSIONS_PER_WEEK\",\"target\":0,"
                + "\"startsOn\":\"2026-09-21\"}]}");

        assertInvalidValue("{\"schemaVersion\":1,\"exportedOnLocalDate\":\"2026-09-21\","
                + "\"routines\":[{\"id\":\"r1\",\"name\":\"Ciclo\",\"kind\":\"CYCLE\","
                + "\"anchorDate\":\"2026-09-21\",\"slots\":[{\"dayIndex\":-1}]}]}");
    }

    private static void assertInvalidValue(String json) {
        BackupParseException ex = assertThrows(
                BackupParseException.class, () -> UserDataJsonParser.parse(json));
        assertEquals(Reason.INVALID_VALUE, ex.reason());
    }

    private static <T> List<T> list(T item) {
        return Collections.singletonList(item);
    }
}
