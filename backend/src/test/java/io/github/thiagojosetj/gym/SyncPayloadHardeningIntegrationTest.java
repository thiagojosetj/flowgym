package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests guarding server-side validation of sync push payloads:
 * <ul>
 *     <li>Non-object JSON values (arrays/scalars) are rejected with {@code 400 INVALID_SYNC_PAYLOAD}.</li>
 *     <li>Payloads exceeding {@code flowgym.sync.max-payload-bytes} in UTF-8 bytes (including multi-byte
 *     characters) are rejected with {@code 413 PAYLOAD_TOO_LARGE}.</li>
 *     <li>Valid JSON objects within bounds succeed with {@code 200 ACCEPTED}.</li>
 * </ul>
 */
class SyncPayloadHardeningIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void rejectsArrayAndScalarPayloadsWithInvalidSyncPayload() throws Exception {
        String token = registerAndGetToken("payload-type@flowgym.example");
        String entityId = UUID.randomUUID().toString();

        String arrayBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_template",
                        "id", entityId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", List.of("not", "an", "object")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(arrayBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SYNC_PAYLOAD"));

        String scalarBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_template",
                        "id", entityId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", "just-a-string"))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scalarBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SYNC_PAYLOAD"));
    }

    @Test
    void rejectsOversizedUtf8PayloadWithHttp413AndAcceptsWithinBounds() throws Exception {
        String token = registerAndGetToken("payload-size@flowgym.example");
        String entityId = UUID.randomUUID().toString();

        // Multi-byte UTF-8 character ('ç' = 2 bytes) exceeds 262,144 UTF-8 bytes even with 140k chars.
        String oversizedNotes = "ç".repeat(140_000);
        String oversizedBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_template",
                        "id", entityId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", entityId, "name", "Too Large", "notes", oversizedNotes)))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversizedBody))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));

        String validBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_template",
                        "id", entityId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", entityId, "name", "Valid Push")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"));
    }

    @Test
    void rejectsNullPushItemAndWhitespacePaddedActiveSession() throws Exception {
        String token = registerAndGetToken("push-guards@flowgym.example");
        String sessionId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"changes\":[null]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String paddedActiveBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_session",
                        "id", sessionId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", sessionId, "status", " ACTIVE ", "name", "Push A")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paddedActiveBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACTIVE_SESSION_NOT_SYNCABLE"));
    }

    @Test
    void enforcesAppendOnlyImmutabilityAndRejectsAppendOnlyDeletion() throws Exception {
        String token = registerAndGetToken("append-immut@flowgym.example");
        String eventId = UUID.randomUUID().toString();

        String deleteEventBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "routine_adjustment",
                        "id", eventId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", true,
                        "payload", Map.of("id", eventId, "kind", "SKIP")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(deleteEventBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPEND_ONLY_DELETE_NOT_ALLOWED"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sync_event WHERE entity_id = ?", Integer.class, eventId))
                .isZero();

        String createEventBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "routine_adjustment",
                        "id", eventId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", eventId, "kind", "SKIP")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEventBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1));

        // Exact retry stays idempotent ACCEPTED
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createEventBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"));

        // Different payload for the same append-only event UUID returns CONFLICT with canonical serverRecord
        String mutatedEventBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "routine_adjustment",
                        "id", eventId,
                        "updatedAt", "2026-12-01T15:01:00Z",
                        "deleted", false,
                        "payload", Map.of("id", eventId, "kind", "SHIFT")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mutatedEventBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("CONFLICT"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1))
                .andExpect(jsonPath("$.results[0].previousServerVersion").value(1))
                .andExpect(jsonPath("$.results[0].serverRecord.payload.kind").value("SKIP"));
    }

    @Test
    void forcesResyncWhenPullCursorExceedsUserHighWaterMark() throws Exception {
        String token = registerAndGetToken("future-cursor@flowgym.example");
        String entityId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", entityId,
                                        "updatedAt", "2026-12-01T15:00:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", entityId, "name", "Baseline")))))))
                .andExpect(status().isOk());

        MvcResult snapshotResult = mockMvc.perform(get("/api/v1/sync/pull")
                        .param("cursor", "0")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode snapshotJson = objectMapper.readTree(snapshotResult.getResponse().getContentAsString());
        long validCursor = snapshotJson.get("nextCursor").asLong();
        assertThat(validCursor).isPositive();

        // Exact current high-water mark stays caught up without forcing resync
        mockMvc.perform(get("/api/v1/sync/pull")
                        .param("cursor", String.valueOf(validCursor))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resyncRequired").value(false))
                .andExpect(jsonPath("$.changes").isEmpty());

        // Corrupted / ahead-of-server cursor forces full resync
        mockMvc.perform(get("/api/v1/sync/pull")
                        .param("cursor", String.valueOf(validCursor + 500L))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resyncRequired").value(true))
                .andExpect(jsonPath("$.nextCursor").value(0))
                .andExpect(jsonPath("$.changes").isEmpty());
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
}
