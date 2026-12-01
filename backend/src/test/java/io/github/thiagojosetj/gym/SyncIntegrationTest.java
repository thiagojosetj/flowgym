package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.sync.application.TombstonePurgeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SyncIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TombstonePurgeService tombstonePurgeService;

    @Test
    void rejectsUnauthenticatedSyncRequests() throws Exception {
        mockMvc.perform(post("/api/v1/sync/push")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"changes\":[]}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/sync/pull"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void pushIsIdempotentByUuidWhenRetriedAndDoesNotDuplicateChangeLog() throws Exception {
        String token = registerAndGetToken("idempotent@flowgym.app");
        String tplId = UUID.randomUUID().toString();
        String body = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_template",
                        "id", tplId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", tplId, "name", "Push A")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1));

        // Exact retry (e.g. client crashed before persisting serverVersion)
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1));

        Integer aggregateCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sync_aggregate WHERE entity_id = ?", Integer.class, tplId);
        Integer changeLogCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM change_log WHERE entity_id = ?", Integer.class, tplId);
        assertThat(aggregateCount).isEqualTo(1);
        assertThat(changeLogCount).isEqualTo(1);
    }

    @Test
    void rejectsActiveWorkoutSessionsFromSync() throws Exception {
        String token = registerAndGetToken("active-session@flowgym.app");
        String sessionId = UUID.randomUUID().toString();
        String body = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "workout_session",
                        "id", sessionId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", sessionId, "status", "ACTIVE", "name", "Push A")))));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACTIVE_SESSION_NOT_SYNCABLE"));
    }

    @Test
    void handlesAppendOnlyUnionAndBodyMeasurementWarningAndUserSettingLww() throws Exception {
        String token = registerAndGetToken("strategies@flowgym.app");
        String adjId = UUID.randomUUID().toString();
        String bmId = UUID.randomUUID().toString();

        // 1. Append-only event union (sent twice -> 1 change_log, 1 sync_event)
        String eventBody = objectMapper.writeValueAsString(Map.of(
                "changes", List.of(Map.of(
                        "type", "routine_adjustment",
                        "id", adjId,
                        "updatedAt", "2026-12-01T15:00:00Z",
                        "deleted", false,
                        "payload", Map.of("id", adjId, "kind", "SKIP")))));
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"));
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sync_event WHERE entity_id = ?", Integer.class, adjId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM change_log WHERE entity_id = ?", Integer.class, adjId))
                .isEqualTo(1);

        // 2. Body measurement LWW with warning when baseVersion diverges
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "body_measurement",
                                        "id", bmId,
                                        "updatedAt", "2026-12-01T15:00:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", bmId, "weightGrams", 80000)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1));

        // Update with matching baseVersion=1 -> ACCEPTED
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "body_measurement",
                                        "id", bmId,
                                        "baseVersion", 1,
                                        "updatedAt", "2026-12-01T15:05:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", bmId, "weightGrams", 80200)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(2));

        // Stale baseVersion=1 -> LWW overwrites to v3 and emits ACCEPTED_WITH_CONFLICT_WARNING
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "body_measurement",
                                        "id", bmId,
                                        "baseVersion", 1,
                                        "updatedAt", "2026-12-01T15:06:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", bmId, "weightGrams", 80500)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED_WITH_CONFLICT_WARNING"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(3))
                .andExpect(jsonPath("$.results[0].previousServerVersion").value(2));

        // 3. User setting LWW uses server clock regardless of skewed client timestamp
        testClock.advance(Duration.ofMinutes(10));
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "user_setting",
                                        "id", "weight_unit",
                                        "updatedAt", "2025-01-01T00:00:00Z",
                                        "deleted", false,
                                        "payload", Map.of("key", "weight_unit", "value", "POUND")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverUpdatedAt").value("2026-12-01T15:10:00Z"));
    }

    @Test
    void isolatesDataStrictlyByAuthenticatedUser() throws Exception {
        String tokenA = registerAndGetToken("usera@flowgym.app");
        String tokenB = registerAndGetToken("userb@flowgym.app");
        String sharedLookingId = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", sharedLookingId,
                                        "updatedAt", "2026-12-01T15:00:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", sharedLookingId, "name", "Treino A")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"));

        // User B pulls nothing and can create its own record without seeing or colliding with User A
        mockMvc.perform(get("/api/v1/sync/pull").param("cursor", "0")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changes.length()").value(0));

        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", sharedLookingId,
                                        "updatedAt", "2026-12-01T15:00:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", sharedLookingId, "name", "Treino B")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1));
    }

    @Test
    void simulatesTwoDevicesWithOptimisticConflictAndConflictCopyConvergence() throws Exception {
        String deviceAToken = registerAndGetToken("twodevices@flowgym.app");
        String deviceBToken = loginAndGetToken("twodevices@flowgym.app", "StrongPass123", "Tablet B");
        String templateId = UUID.randomUUID().toString();

        // Device A creates template v1
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + deviceAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", templateId,
                                        "updatedAt", "2026-12-01T15:00:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", templateId, "name", "Push A", "sets", 3)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1));

        // Device B pulls snapshot -> sees v1 and saves cursor
        JsonNode pullB1 = pull(deviceBToken, 0);
        assertThat(pullB1.get("fullSnapshot").asBoolean()).isTrue();
        assertThat(pullB1.get("changes")).hasSize(1);
        assertThat(pullB1.get("changes").get(0).get("serverVersion").asLong()).isEqualTo(1L);
        long cursorB = pullB1.get("nextCursor").asLong();

        // Both edit offline: Device A pushes v1 -> v2 first
        testClock.advance(Duration.ofMinutes(1));
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + deviceAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", templateId,
                                        "baseVersion", 1,
                                        "updatedAt", "2026-12-01T15:01:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", templateId, "name", "Push A", "sets", 4)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(2));

        // Device B pushes stale baseVersion=1 -> receives CONFLICT with canonical v2 payload
        testClock.advance(Duration.ofMinutes(1));
        MvcResult conflictResult = mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + deviceBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", templateId,
                                        "baseVersion", 1,
                                        "updatedAt", "2026-12-01T15:02:00Z",
                                        "deleted", false,
                                        "payload", Map.of("id", templateId, "name", "Push A", "sets", 5)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("CONFLICT"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(2))
                .andExpect(jsonPath("$.results[0].serverRecord.payload.sets").value(4))
                .andReturn();

        JsonNode conflictJson = objectMapper.readTree(conflictResult.getResponse().getContentAsString());
        assertThat(conflictJson.get("results").get(0).get("serverRecord").get("id").asString())
                .isEqualTo(templateId);

        // Device B preserves its edit as a conflict copy with a new UUID and pushes it
        String conflictCopyId = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + deviceBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", conflictCopyId,
                                        "updatedAt", "2026-12-01T15:02:30Z",
                                        "deleted", false,
                                        "payload", Map.of(
                                                "id", conflictCopyId,
                                                "name", "Push A (conflito — Tablet B)",
                                                "sets", 5)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(1));

        // Device B pulls incrementally from cursorB -> sees canonical v2 AND its conflict copy
        JsonNode pullB2 = pull(deviceBToken, cursorB);
        assertThat(pullB2.get("resyncRequired").asBoolean()).isFalse();
        assertThat(pullB2.get("changes")).hasSize(2);

        // Device A pulls -> converges with both templates (neither device lost data)
        JsonNode pullA = pull(deviceAToken, 0);
        assertThat(pullA.get("changes")).hasSize(2);
    }

    @Test
    void propagatesTombstoneAndForcesFullResyncAfter90DayPurge() throws Exception {
        String token = registerAndGetToken("tombstone@flowgym.app");
        String deletedTemplateId = UUID.randomUUID().toString();
        String survivingTemplateId = UUID.randomUUID().toString();

        // Create two templates
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(
                                        Map.of(
                                                "type", "workout_template",
                                                "id", deletedTemplateId,
                                                "updatedAt", "2026-12-01T15:00:00Z",
                                                "deleted", false,
                                                "payload", Map.of("id", deletedTemplateId, "name", "Antigo")),
                                        Map.of(
                                                "type", "workout_template",
                                                "id", survivingTemplateId,
                                                "updatedAt", "2026-12-01T15:00:00Z",
                                                "deleted", false,
                                                "payload", Map.of("id", survivingTemplateId, "name", "Atual")))))))
                .andExpect(status().isOk());

        // Client B syncs at cursorBeforeDelete (sees both templates)
        long cursorBeforeDelete = pull(token, 0).get("nextCursor").asLong();

        // Client A deletes deletedTemplateId -> tombstone created
        testClock.advance(Duration.ofHours(1));
        token = loginAndGetToken("tombstone@flowgym.app", "StrongPass123", "Pixel 9");
        mockMvc.perform(post("/api/v1/sync/push")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "changes", List.of(Map.of(
                                        "type", "workout_template",
                                        "id", deletedTemplateId,
                                        "baseVersion", 1,
                                        "updatedAt", "2026-12-01T16:00:00Z",
                                        "deleted", true,
                                        "payload", Map.of("id", deletedTemplateId)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[0].serverVersion").value(2));

        // Before 90 days, incremental pull delivers the tombstone
        JsonNode incremental = pull(token, cursorBeforeDelete);
        assertThat(incremental.get("resyncRequired").asBoolean()).isFalse();
        assertThat(incremental.get("changes")).hasSize(1);
        assertThat(incremental.get("changes").get(0).get("id").asString()).isEqualTo(deletedTemplateId);
        assertThat(incremental.get("changes").get(0).get("deleted").asBoolean()).isTrue();
        long cursorAfterDelete = incremental.get("nextCursor").asLong();

        // Advance clock past 90 days and run tombstone purge
        testClock.advance(Duration.ofDays(91));
        token = loginAndGetToken("tombstone@flowgym.app", "StrongPass123", "Pixel 9");
        int purged = tombstonePurgeService.purgeExpiredTombstones();
        assertThat(purged).isEqualTo(1);

        // Stale client with cursorBeforeDelete gets resyncRequired=true
        JsonNode expiredPull = pull(token, cursorBeforeDelete);
        assertThat(expiredPull.get("resyncRequired").asBoolean()).isTrue();
        assertThat(expiredPull.get("changes")).isEmpty();

        // Client resets cursor to 0 -> full snapshot contains only survivingTemplateId
        JsonNode fullResync = pull(token, 0);
        assertThat(fullResync.get("resyncRequired").asBoolean()).isFalse();
        assertThat(fullResync.get("fullSnapshot").asBoolean()).isTrue();
        assertThat(fullResync.get("changes")).hasSize(1);
        assertThat(fullResync.get("changes").get(0).get("id").asString()).isEqualTo(survivingTemplateId);

        // Client that already saw the tombstone (cursorAfterDelete) is NOT forced to resync
        JsonNode upToDateClientPull = pull(token, cursorAfterDelete);
        assertThat(upToDateClientPull.get("resyncRequired").asBoolean()).isFalse();
    }

    private JsonNode pull(String token, long cursor) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/sync/pull")
                        .param("cursor", String.valueOf(cursor))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String registerAndGetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "StrongPass123",
                                "displayName", "Atleta",
                                "deviceLabel", "Pixel 9"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }

    private String loginAndGetToken(String email, String password, String deviceLabel) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password,
                                "deviceLabel", deviceLabel))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }
}
