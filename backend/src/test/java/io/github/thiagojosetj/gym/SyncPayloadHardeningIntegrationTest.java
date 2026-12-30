package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.identity.persistence.AppUserRepository;
import io.github.thiagojosetj.gym.sync.application.SyncService;
import io.github.thiagojosetj.gym.sync.domain.SyncPushStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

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

    @Autowired
    private SyncService syncService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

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

    @Test
    void locksUserRowDuringPushAndDetectsConcurrentUpdateConflictWithoutLostUpdate() throws Exception {
        registerAndGetToken("sync-lock@flowgym.example");
        UUID userId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE email = ?",
                UUID.class,
                "sync-lock@flowgym.example");
        assertThat(userId).isNotNull();

        String entityId = UUID.randomUUID().toString();
        var initial = syncService.push(userId, List.of(new SyncService.PushItemCommand(
                "workout_template",
                entityId,
                null,
                testClock.instant(),
                false,
                objectMapper.readTree("{\"id\":\"" + entityId + "\",\"name\":\"v1\"}"))));
        assertThat(initial.get(0).status()).isEqualTo(SyncPushStatus.ACCEPTED);

        // Part A (deterministic): push must wait until an active FOR NO KEY UPDATE lock releases.
        CountDownLatch lockAcquired = new CountDownLatch(1);
        AtomicLong lockReleasedAtNanos = new AtomicLong(0);
        AtomicLong pushCompletedAtNanos = new AtomicLong(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> holder = pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                appUserRepository.lockUserRowForUpdate(userId);
                lockAcquired.countDown();
                try {
                    Thread.sleep(300L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                lockReleasedAtNanos.set(System.nanoTime());
            }));
            assertThat(lockAcquired.await(5, TimeUnit.SECONDS)).isTrue();
            Future<List<SyncService.PushItemResult>> blockedPush = pool.submit(() -> {
                List<SyncService.PushItemResult> res = syncService.push(userId, List.of(
                        new SyncService.PushItemCommand(
                                "workout_template",
                                entityId,
                                1L,
                                testClock.instant().plusSeconds(1),
                                false,
                                objectMapper.readTree("{\"id\":\"" + entityId + "\",\"name\":\"v2-lock\"}"))));
                pushCompletedAtNanos.set(System.nanoTime());
                return res;
            });
            holder.get(10, TimeUnit.SECONDS);
            List<SyncService.PushItemResult> blockedRes = blockedPush.get(10, TimeUnit.SECONDS);
            assertThat(blockedRes.get(0).status()).isEqualTo(SyncPushStatus.ACCEPTED);
            assertThat(blockedRes.get(0).serverVersion()).isEqualTo(2L);
            assertThat(pushCompletedAtNanos.get()).isGreaterThanOrEqualTo(lockReleasedAtNanos.get());

            // Part B (real race): two concurrent updates on baseVersion=2 produce 1 ACCEPTED and 1 CONFLICT.
            CyclicBarrier barrier = new CyclicBarrier(2);
            Future<SyncService.PushItemResult> racerA = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return syncService.push(userId, List.of(new SyncService.PushItemCommand(
                        "workout_template",
                        entityId,
                        2L,
                        testClock.instant().plusSeconds(2),
                        false,
                        objectMapper.readTree("{\"id\":\"" + entityId + "\",\"name\":\"race-A\"}")))).get(0);
            });
            Future<SyncService.PushItemResult> racerB = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return syncService.push(userId, List.of(new SyncService.PushItemCommand(
                        "workout_template",
                        entityId,
                        2L,
                        testClock.instant().plusSeconds(3),
                        false,
                        objectMapper.readTree("{\"id\":\"" + entityId + "\",\"name\":\"race-B\"}")))).get(0);
            });

            SyncService.PushItemResult resA = racerA.get(10, TimeUnit.SECONDS);
            SyncService.PushItemResult resB = racerB.get(10, TimeUnit.SECONDS);
            List<SyncPushStatus> statuses = List.of(resA.status(), resB.status());
            assertThat(statuses).containsExactlyInAnyOrder(SyncPushStatus.ACCEPTED, SyncPushStatus.CONFLICT);
            SyncService.PushItemResult loser = resA.status() == SyncPushStatus.CONFLICT ? resA : resB;
            assertThat(loser.serverVersion()).isEqualTo(3L);
            assertThat(loser.serverRecord()).isNotNull();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void serializesConcurrentCreatesOfSameEntityWithoutHttp500() throws Exception {
        registerAndGetToken("sync-create-race@flowgym.example");
        UUID userId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE email = ?",
                UUID.class,
                "sync-create-race@flowgym.example");
        assertThat(userId).isNotNull();

        String entityId = UUID.randomUUID().toString();
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<SyncService.PushItemResult> racerA = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return syncService.push(userId, List.of(new SyncService.PushItemCommand(
                        "workout_template",
                        entityId,
                        null,
                        testClock.instant(),
                        false,
                        objectMapper.readTree("{\"id\":\"" + entityId + "\",\"name\":\"create-A\"}")))).get(0);
            });
            Future<SyncService.PushItemResult> racerB = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return syncService.push(userId, List.of(new SyncService.PushItemCommand(
                        "workout_template",
                        entityId,
                        null,
                        testClock.instant().plusSeconds(1),
                        false,
                        objectMapper.readTree("{\"id\":\"" + entityId + "\",\"name\":\"create-B\"}")))).get(0);
            });

            List<SyncPushStatus> statuses = List.of(
                    racerA.get(10, TimeUnit.SECONDS).status(),
                    racerB.get(10, TimeUnit.SECONDS).status());
            assertThat(statuses).containsExactlyInAnyOrder(SyncPushStatus.ACCEPTED, SyncPushStatus.CONFLICT);
        } finally {
            pool.shutdownNow();
        }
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
