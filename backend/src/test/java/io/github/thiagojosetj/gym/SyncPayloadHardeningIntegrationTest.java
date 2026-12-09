package io.github.thiagojosetj.gym;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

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
