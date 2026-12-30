package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.identity.persistence.AppUserRepository;
import io.github.thiagojosetj.gym.shared.domain.DomainException;
import io.github.thiagojosetj.gym.sharing.application.ShareLinkWriter;
import io.github.thiagojosetj.gym.sharing.application.SharingProperties;
import io.github.thiagojosetj.gym.sharing.application.SharingService;
import io.github.thiagojosetj.gym.sharing.domain.ShareKind;
import io.github.thiagojosetj.gym.sharing.domain.SharingErrorCode;
import io.github.thiagojosetj.gym.sharing.persistence.ShareLinkEntity;
import io.github.thiagojosetj.gym.sharing.persistence.ShareLinkRepository;
import io.github.thiagojosetj.gym.sharing.web.CreateShareRequest;
import io.github.thiagojosetj.gym.sharing.web.ShareSummaryResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests guarding server-side storage bounds on shared snapshots:
 * <ul>
 *     <li>Serialized JSONB snapshots exceeding {@code flowgym.sharing.max-snapshot-bytes} in UTF-8
 *     bytes (even when character count is below the limit) fail with {@code 413 SHARE_PAYLOAD_TOO_LARGE}.</li>
 *     <li>Per-user active share quota ({@code flowgym.sharing.max-active-shares-per-user}) isolates
 *     accounts and excludes revoked or expired links at the exact boundary {@code expiresAt <= now}.</li>
 * </ul>
 */
@TestPropertySource(properties = {
        "flowgym.sharing.max-snapshot-bytes=2048",
        "flowgym.sharing.max-active-shares-per-user=2"
})
class SharingHardeningIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShareLinkRepository shareLinkRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private SharingService sharingService;

    @Autowired
    private ShareLinkWriter shareLinkWriter;

    @Autowired
    private SharingProperties sharingProperties;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void rejectsOversizedUtf8SnapshotWithHttp413WhileAcceptingWithinLimit() throws Exception {
        String token = registerAndGetToken("share-size@flowgym.example");
        String tplId = UUID.randomUUID().toString();

        // 950 + 300 'ç' chars keeps serialized char count (~1,600) below 2,048 while UTF-8 bytes
        // (~2,850) exceed 2,048 bytes, catching char-length vs UTF-8 byte-length bugs.
        Map<String, Object> oversizedTemplate = sampleTemplate(
                tplId,
                "Treino Grande",
                "ç".repeat(300),
                "ç".repeat(950));
        String oversizedBody = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "includeNotes", true,
                "template", oversizedTemplate));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversizedBody))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("SHARE_PAYLOAD_TOO_LARGE"));

        Map<String, Object> smallTemplate = sampleTemplate(tplId, "Treino Enxuto", "Curto", null);
        String smallBody = objectMapper.writeValueAsString(Map.of(
                "kind", "WORKOUT_TEMPLATE",
                "template", smallTemplate));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(smallBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").isNotEmpty());
    }

    @Test
    void enforcesPerUserActiveShareQuotaAndFreesSlotsOnRevocationAndExpiration() throws Exception {
        String tokenA = registerAndGetToken("quota-a@flowgym.example");
        String tokenB = registerAndGetToken("quota-b@flowgym.example");

        String nonExpiringId = createTemplateShare(tokenA, "Treino A1", null);
        createTemplateShare(tokenA, "Treino A2", 1);

        // 3rd active share for user A must be rejected with 429 ACTIVE_SHARE_LIMIT_REACHED.
        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shareBody("Treino A3", null)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("ACTIVE_SHARE_LIMIT_REACHED"));

        // Quota is isolated per owner: user B can still publish.
        createTemplateShare(tokenB, "Treino B1", null);

        // Revoking one active share frees a slot immediately for user A.
        mockMvc.perform(delete("/api/v1/shares/" + nonExpiringId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        createTemplateShare(tokenA, "Treino A4", null);

        // User A again has 2 active shares (one expiring at +1d, one non-expiring).
        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shareBody("Treino A5", null)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("ACTIVE_SHARE_LIMIT_REACHED"));

        // Exact expiration boundary (expiresAt == now) also frees the slot.
        testClock.advance(Duration.ofDays(1));
        String freshTokenA = loginAndGetToken("quota-a@flowgym.example");
        createTemplateShare(freshTokenA, "Treino A6", null);
    }

    @Test
    void filtersSharesBySourceIdEvenWithoutKindAndRejectsNullListElements() throws Exception {
        String token = registerAndGetToken("share-filter-null@flowgym.example");
        String sourceA = UUID.randomUUID().toString();
        String sourceB = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "includePlannedWeights", true,
                                "template", assistedTemplate(sourceA, "Assisted Pull-up", -20_000L)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceId").value(sourceA));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", sampleTemplate(sourceB, "Treino B", "Curto", null)))))
                .andExpect(status().isCreated());

        // Filtering by sourceId without kind must still return only sourceA
        MvcResult filtered = mockMvc.perform(get("/api/v1/shares")
                        .param("sourceId", sourceA)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sourceId").value(sourceA))
                .andReturn();
        String codeA = objectMapper.readTree(filtered.getResponse().getContentAsString())
                .get(0).get("code").asString();

        // Resolving assisted template preserves negative assistance weight
        mockMvc.perform(get("/api/v1/shares/" + codeA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.template.exercises[0].sets[0].targetWeightGrams").value(-20000));

        // Null elements inside lists must yield 400 VALIDATION_ERROR, never 500 NPE
        String nullExercises = "{\"kind\":\"WORKOUT_TEMPLATE\",\"template\":{\"name\":\"Bad\",\"exercises\":[null]}}";
        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nullExercises))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String validExerciseJson = objectMapper.writeValueAsString(
                sampleTemplate(UUID.randomUUID().toString(), "Ok", null, null).get("exercises"));
        String nullGroups = "{\"kind\":\"WORKOUT_TEMPLATE\",\"template\":{\"name\":\"Bad\",\"groups\":[null],\"exercises\":"
                + validExerciseJson + "}}";
        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nullGroups))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String nullSets = "{\"kind\":\"WORKOUT_TEMPLATE\",\"template\":{\"name\":\"Bad\",\"exercises\":[{\"position\":0,\"restSeconds\":60,\"sideMode\":\"COMBINED\",\"exercise\":{\"name\":\"Supino\",\"trackingType\":\"WEIGHT_REPS\",\"loadBasis\":\"TOTAL\",\"implementCount\":1,\"laterality\":\"BILATERAL\"},\"sets\":[null]}]}}";
        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nullSets))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void rejectsTargetWeightGramsExceedingAndroidDomainBoundWhileAcceptingBoundary() throws Exception {
        String token = registerAndGetToken("share-weight-bound@flowgym.example");

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "includePlannedWeights", true,
                                "template", assistedTemplate(
                                        UUID.randomUUID().toString(),
                                        "Acima de 1t",
                                        1_000_001L)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SHARE_PAYLOAD"));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "includePlannedWeights", true,
                                "template", assistedTemplate(
                                        UUID.randomUUID().toString(),
                                        "Limite exato 1t",
                                        1_000_000L)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").isNotEmpty());
    }

    @Test
    void retriesShareCodeCollisionInRequiresNewWithoutAbortingOuterTransaction() throws Exception {
        registerAndGetToken("share-collision@flowgym.example");
        UUID ownerUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE email = ?",
                UUID.class,
                "share-collision@flowgym.example");
        assertNotNull(ownerUserId);

        Instant now = testClock.instant();
        shareLinkWriter.saveAndFlushInNewTransaction(new ShareLinkEntity(
                UUID.randomUUID(),
                ownerUserId,
                ShareKind.WORKOUT_TEMPLATE,
                UUID.randomUUID().toString(),
                "Existing Share",
                "COLLIDE1",
                "existing-opaque-token-for-collision-test",
                false,
                false,
                "{}",
                now,
                null));

        AtomicBoolean suppressedCollisionCheck = new AtomicBoolean(false);
        ShareLinkRepository racingRepository = (ShareLinkRepository) Proxy.newProxyInstance(
                ShareLinkRepository.class.getClassLoader(),
                new Class<?>[]{ShareLinkRepository.class},
                (proxy, method, args) -> {
                    if ("existsByShareCode".equals(method.getName())
                            && args != null
                            && args.length == 1
                            && "COLLIDE1".equals(args[0])
                            && suppressedCollisionCheck.compareAndSet(false, true)) {
                        return false;
                    }
                    try {
                        return method.invoke(shareLinkRepository, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getCause();
                    }
                });

        List<UUID> attemptedIds = new ArrayList<>();
        ShareLinkWriter trackingWriter = new ShareLinkWriter(shareLinkRepository) {
            @Override
            public ShareLinkEntity saveAndFlushInNewTransaction(ShareLinkEntity entity) {
                attemptedIds.add(entity.getId());
                return shareLinkWriter.saveAndFlushInNewTransaction(entity);
            }
        };

        List<String> codes = List.of("COLLIDE1", "FRESH234");
        AtomicInteger codeIdx = new AtomicInteger(0);
        SharingService service = new SharingService(
                appUserRepository,
                racingRepository,
                trackingWriter,
                sharingProperties,
                objectMapper,
                testClock,
                () -> codes.get(codeIdx.getAndIncrement()));

        CreateShareRequest request = objectMapper.readValue(
                shareBody("Treino Colisao", null),
                CreateShareRequest.class);

        ShareSummaryResponse summary = transactionTemplate.execute(status -> {
            ShareSummaryResponse created = service.createShare(ownerUserId, request);
            assertFalse(status.isRollbackOnly());
            assertTrue(shareLinkRepository.existsByShareCode("COLLIDE1"));
            return created;
        });

        assertNotNull(summary);
        assertEquals("FRESH234", summary.code());
        assertEquals(2, attemptedIds.size());
        assertNotEquals(attemptedIds.get(0), attemptedIds.get(1));
        assertTrue(shareLinkRepository.findByShareCode("FRESH234").isPresent());
    }

    @Test
    void locksUserRowForQuotaAndRejectsConcurrentShareAboveLimitWithoutDeadlock() throws Exception {
        registerAndGetToken("share-quota-race@flowgym.example");
        UUID ownerUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE email = ?",
                UUID.class,
                "share-quota-race@flowgym.example");
        assertNotNull(ownerUserId);

        CreateShareRequest req1 = objectMapper.readValue(shareBody("Treino 1", null), CreateShareRequest.class);
        CreateShareRequest req2 = objectMapper.readValue(shareBody("Treino 2", null), CreateShareRequest.class);
        CreateShareRequest req3 = objectMapper.readValue(shareBody("Treino 3", null), CreateShareRequest.class);

        // Part A (deterministic): createShare waits for FOR NO KEY UPDATE and succeeds with REQUIRES_NEW child insert.
        CountDownLatch lockAcquired = new CountDownLatch(1);
        AtomicLong lockReleasedAtNanos = new AtomicLong(0);
        AtomicLong createCompletedAtNanos = new AtomicLong(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> holder = pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                appUserRepository.lockUserRowForUpdate(ownerUserId);
                lockAcquired.countDown();
                try {
                    Thread.sleep(300L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                lockReleasedAtNanos.set(System.nanoTime());
            }));
            assertTrue(lockAcquired.await(5, TimeUnit.SECONDS));
            Future<ShareSummaryResponse> blockedCreate = pool.submit(() -> {
                ShareSummaryResponse created = sharingService.createShare(ownerUserId, req1);
                createCompletedAtNanos.set(System.nanoTime());
                return created;
            });
            holder.get(10, TimeUnit.SECONDS);
            assertNotNull(blockedCreate.get(10, TimeUnit.SECONDS));
            assertTrue(createCompletedAtNanos.get() >= lockReleasedAtNanos.get());

            // Part B (real race): quota is 2, 1 share already exists -> 2 concurrent creates produce 1 OK and 1 429.
            CyclicBarrier barrier = new CyclicBarrier(2);
            Future<String> racerA = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                try {
                    sharingService.createShare(ownerUserId, req2);
                    return "OK";
                } catch (DomainException ex) {
                    return ex.code();
                }
            });
            Future<String> racerB = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                try {
                    sharingService.createShare(ownerUserId, req3);
                    return "OK";
                } catch (DomainException ex) {
                    return ex.code();
                }
            });

            List<String> outcomes = List.of(
                    racerA.get(10, TimeUnit.SECONDS),
                    racerB.get(10, TimeUnit.SECONDS));
            assertTrue(outcomes.contains("OK"));
            assertTrue(outcomes.contains(SharingErrorCode.ACTIVE_SHARE_LIMIT_REACHED));
            assertEquals(2L, shareLinkRepository.countActiveByOwnerUserId(ownerUserId, testClock.instant()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectsNonContiguousTemplateGroupPositionsWhileAcceptingContiguousGroups() throws Exception {
        String token = registerAndGetToken("share-groups@flowgym.example");

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", templateWithGroups(
                                        List.of(groupMap("A", 1)),
                                        null)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SHARE_PAYLOAD"));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", templateWithGroups(
                                        List.of(groupMap("A", 0), groupMap("B", 2)),
                                        null)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SHARE_PAYLOAD"));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", templateWithGroups(
                                        List.of(groupMap("A", 0), groupMap("B", 0)),
                                        null)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SHARE_PAYLOAD"));

        mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "kind", "WORKOUT_TEMPLATE",
                                "template", templateWithGroups(
                                        List.of(groupMap("A", 0), groupMap("B", 1)),
                                        1)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").isNotEmpty());
    }

    private static Map<String, Object> groupMap(String label, int position) {
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("label", label);
        group.put("restAfterRoundSeconds", 60);
        group.put("position", position);
        return group;
    }

    private static Map<String, Object> templateWithGroups(
            List<Map<String, Object>> groups,
            Integer exerciseGroupPosition) {
        Map<String, Object> tpl = sampleTemplate(
                UUID.randomUUID().toString(),
                "Treino com Grupos",
                "Superserie",
                null);
        tpl.put("groups", groups);
        if (exerciseGroupPosition != null) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> exercises = (List<Map<String, Object>>) tpl.get("exercises");
            exercises.get(0).put("groupPosition", exerciseGroupPosition);
        }
        return tpl;
    }

    private static Map<String, Object> assistedTemplate(
            String sourceTemplateId, String name, long targetWeightGrams) {
        Map<String, Object> tpl = sampleTemplate(sourceTemplateId, name, "Assistida", null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> exercises = (List<Map<String, Object>>) tpl.get("exercises");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sets = (List<Map<String, Object>>) exercises.get(0).get("sets");
        sets.get(0).put("targetWeightGrams", targetWeightGrams);
        return tpl;
    }

    private String loginAndGetToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "StrongPass!23"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asString();
    }

    private String createTemplateShare(String token, String name, Integer expiresInDays)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/shares")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shareBody(name, expiresInDays)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("id")
                .asString();
    }

    private String shareBody(String name, Integer expiresInDays) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("kind", "WORKOUT_TEMPLATE");
        if (expiresInDays != null) {
            payload.put("expiresInDays", expiresInDays);
        }
        payload.put("template", sampleTemplate(
                UUID.randomUUID().toString(), name, "Descrição curta", null));
        return objectMapper.writeValueAsString(payload);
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
            String description,
            String templateNote) {
        Map<String, Object> setMap = new LinkedHashMap<>();
        setMap.put("position", 0);
        setMap.put("targetRepsMin", 8);
        setMap.put("targetRepsMax", 10);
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
        tplExercise.put("sideMode", "COMBINED");
        tplExercise.put("exercise", exercise);
        tplExercise.put("sets", List.of(setMap));

        Map<String, Object> tpl = new LinkedHashMap<>();
        tpl.put("sourceTemplateId", sourceTemplateId);
        tpl.put("name", name);
        tpl.put("description", description);
        tpl.put("notes", templateNote);
        tpl.put("groups", List.of());
        tpl.put("exercises", List.of(tplExercise));
        return tpl;
    }
}
