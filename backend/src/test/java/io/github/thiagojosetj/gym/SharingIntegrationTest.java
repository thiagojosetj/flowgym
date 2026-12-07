package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SharingIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void rejectsUnauthenticatedCreationListingAndRevocationWhileKeepingResolutionPublic() throws Exception {
        mockMvc.perform(post("/api/v1/shares")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/shares"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/v1/shares/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/shares/NOTFOUND"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHARE_NOT_FOUND"));
    }

    @Test
    void createsSanitizedTemplateShareByDefaultAndSupportsOptIn() throws Exception {
        String token = registerAndGetToken("author@flowgym.app");
        String tplId = UUID.randomUUID().toString();

        // Default flags (null -> false) must strip weights and notes even if supplied
        String defaultBody = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "template", sampleTemplate(tplId, "Push A", 80_000L, "Nota secreta", "Banco 3")));

        MvcResult createdDefault = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(defaultBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("WORKOUT_TEMPLATE"))
                .andExpect(jsonPath("$.includePlannedWeights").value(false))
                .andExpect(jsonPath("$.includeNotes").value(false))
                .andReturn();

        JsonNode summary = objectMapper.readTree(createdDefault.getResponse().getContentAsString());
        String code = summary.get("code").asString();
        String shareToken = summary.get("token").asString();
        assertThat(code).hasSize(8);
        assertThat(summary.get("shareUrl").asString()).isEqualTo("https://flowgym.example/s/" + code);
        assertThat(summary.get("deepLinkUrl").asString()).isEqualTo("flowgym://share/" + code);

        // Anonymous resolution with dashed lowercase code returns stripped weights & notes
        String dashedLower = code.substring(0, 4).toLowerCase() + "-" + code.substring(4).toLowerCase();
        mockMvc.perform(get("/api/v1/shares/" + dashedLower))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.includePlannedWeights").value(false))
                .andExpect(jsonPath("$.includeNotes").value(false))
                .andExpect(jsonPath("$.template.notes").value(nullValue()))
                .andExpect(jsonPath("$.template.exercises[0].notes").value(nullValue()))
                .andExpect(jsonPath("$.template.exercises[0].sets[0].targetWeightGrams").value(nullValue()));

        // Anonymous resolution by opaque token works identically
        mockMvc.perform(get("/api/v1/shares/" + shareToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.template.name").value("Push A"));

        // Explicit opt-in preserves planned weights and notes
        String optInBody = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "includePlannedWeights", true,
                "includeNotes", true,
                "template", sampleTemplate(tplId, "Push A", 80_000L, "Nota pública", "Banco 3")));

        MvcResult optInRes = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(optInBody))
                .andExpect(status().isCreated())
                .andReturn();
        String optInCode = objectMapper.readTree(optInRes.getResponse().getContentAsString())
                .get("code").asString();

        mockMvc.perform(get("/api/v1/shares/" + optInCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.includePlannedWeights").value(true))
                .andExpect(jsonPath("$.includeNotes").value(true))
                .andExpect(jsonPath("$.template.notes").value("Nota pública"))
                .andExpect(jsonPath("$.template.exercises[0].notes").value("Banco 3"))
                .andExpect(jsonPath("$.template.exercises[0].sets[0].targetWeightGrams").value(80000));
    }

    @Test
    void routineShareAndSnapshotImmutabilityAfterOriginalSyncUpdateOrDelete() throws Exception {
        String authorToken = registerAndGetToken("routine-author@flowgym.app");
        String readerToken = registerAndGetToken("reader@flowgym.app");
        String tplId = UUID.randomUUID().toString();
        String routineId = UUID.randomUUID().toString();

        // Push template to sync first, then publish routine share
        String pushV1 = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_template",
                        "id", tplId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", tplId, "name", "Upper A")))));
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pushV1))
                .andExpect(status().isOk());

        Map<String, Object> routineDto = Map.of(
                "sourceRoutineId", routineId,
                "name", "Upper/Lower",
                "kind", "CYCLE",
                "slots", List.of(
                        Map.of("dayIndex", 0, "templateIndex", 0, "label", "Upper"),
                        Map.of("dayIndex", 1, "label", "Descanso")),
                "templates", List.of(sampleTemplate(tplId, "Upper A", 50_000L, null, null)));

        String shareBody = objectMapper.writeValueAsString(Map.of(
                "kind", "ROUTINE",
                "includePlannedWeights", false,
                "includeNotes", false,
                "routine", routineDto));

        MvcResult created = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shareBody))
                .andExpect(status().isCreated())
                .andReturn();
        String code = objectMapper.readTree(created.getResponse().getContentAsString()).get("code").asString();

        // Author mutates and soft-deletes original template via sync
        String pushDelete = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_template",
                        "id", tplId,
                        "baseVersion", 1,
                        "updatedAt", "2026-12-01T16:00:00Z",
                        "deleted", true,
                        "payload", Map.of("id", tplId, "name", "Renamed & Deleted")))));
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pushDelete))
                .andExpect(status().isOk());

        // Snapshot remains immutable for both anonymous and authenticated readers
        mockMvc.perform(get("/api/v1/shares/" + code)
                        .header("Authorization", "Bearer " + readerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("ROUTINE"))
                .andExpect(jsonPath("$.routine.name").value("Upper/Lower"))
                .andExpect(jsonPath("$.routine.templates[0].name").value("Upper A"))
                .andExpect(jsonPath("$.routine.slots[1].templateIndex").value(nullValue()));
    }

    @Test
    void enforcesAuthorOnlyRevocationAndExpirationWith410Gone() throws Exception {
        String authorToken = registerAndGetToken("owner@flowgym.app");
        String intruderToken = registerAndGetToken("intruder@flowgym.app");
        String tplId = UUID.randomUUID().toString();

        String body = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "expiresInDays", 2,
                "template", sampleTemplate(tplId, "Pull A", 70_000L, null, null)));

        MvcResult created = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode createdJson = objectMapper.readTree(created.getResponse().getContentAsString());
        String shareId = createdJson.get("id").asString();
        String code = createdJson.get("code").asString();

        // Intruder cannot list or revoke author's share
        mockMvc.perform(get("/api/v1/shares")
                        .header("Authorization", "Bearer " + intruderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(delete("/api/v1/shares/" + shareId)
                        .header("Authorization", "Bearer " + intruderToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SHARE_NOT_FOUND"));

        // Author sees it in list and can revoke -> 410 SHARE_REVOKED
        mockMvc.perform(get("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .param("kind", "WORKOUT_TEMPLATE")
                        .param("sourceId", tplId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value(code));

        mockMvc.perform(delete("/api/v1/shares/" + shareId)
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isNoContent());

        // Idempotent revoke
        mockMvc.perform(delete("/api/v1/shares/" + shareId)
                        .header("Authorization", "Bearer " + authorToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/shares/" + code))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("SHARE_REVOKED"));

        // Separate share expiring in 1 day -> 410 SHARE_EXPIRED after clock advances
        String expBody = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "expiresInDays", 1,
                "template", sampleTemplate(UUID.randomUUID().toString(), "Legs", null, null, null)));
        MvcResult expRes = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + authorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expBody))
                .andExpect(status().isCreated())
                .andReturn();
        String expCode = objectMapper.readTree(expRes.getResponse().getContentAsString()).get("code").asString();

        testClock.advance(Duration.ofHours(25));

        mockMvc.perform(get("/api/v1/shares/" + expCode))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("SHARE_EXPIRED"));
    }

    private String registerAndGetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "StrongPass!23",
                                "displayName", "Athlete"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }

    private static Map<String, Object> sampleTemplate(
            String sourceTemplateId,
            String name,
            Long weightGrams,
            String templateNote,
            String exerciseNote) {
        Map<String, Object> setMap = new LinkedHashMap<>();
        setMap.put("position", 0);
        setMap.put("targetRepsMin", 8);
        setMap.put("targetRepsMax", 10);
        setMap.put("targetWeightGrams", weightGrams);
        setMap.put("restSeconds", 90);

        Map<String, Object> exercise = new LinkedHashMap<>();
        exercise.put("catalogCode", "barbell_bench_press");
        exercise.put("name", "Supino reto com barra");
        exercise.put("trackingType", "WEIGHT_REPS");
        exercise.put("loadBasis", "TOTAL");
        exercise.put("implementCount", 1);
        exercise.put("laterality", "BILATERAL");
        exercise.put("primaryMuscleCodes", List.of("chest.middle"));
        exercise.put("secondaryMuscleCodes", List.of("triceps"));
        exercise.put("equipmentCodes", List.of("barbell"));

        Map<String, Object> tplExercise = new LinkedHashMap<>();
        tplExercise.put("position", 0);
        tplExercise.put("restSeconds", 90);
        tplExercise.put("notes", exerciseNote);
        tplExercise.put("sideMode", "COMBINED");
        tplExercise.put("exercise", exercise);
        tplExercise.put("sets", List.of(setMap));

        Map<String, Object> tpl = new LinkedHashMap<>();
        tpl.put("sourceTemplateId", sourceTemplateId);
        tpl.put("name", name);
        tpl.put("description", "Peito e tríceps");
        tpl.put("notes", templateNote);
        tpl.put("groups", List.of());
        tpl.put("exercises", List.of(tplExercise));
        return tpl;
    }
}
