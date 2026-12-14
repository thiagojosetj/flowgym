package io.github.thiagojosetj.gym.data.repository;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.local.row.TemplateGroupRow;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.ShareLinkRecord;
import io.github.thiagojosetj.gym.data.remote.HttpTransport;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.remote.ShareJsonCodec;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ImportResult;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ResolvedShare;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareException;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.SharedExerciseSpec;
import io.github.thiagojosetj.gym.domain.sharing.SharedGroupSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSlotSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedSetSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateExerciseSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.service.SyncScheduler;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ShareRepositoryTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private Context context;
    private AppDatabase database;
    private MutableClock clock;
    private SecureTokenStore tokenStore;
    private AtomicReference<HttpTransport> transportRef;
    private AppContainer container;
    private String currentUserId;

    @Before
    public void setUp() throws Exception {
        context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        clock = new MutableClock(TestContainers.FIXED_CLOCK.instant());
        tokenStore = new SecureTokenStore(
                new File(temp.getRoot(), "tokens.enc"),
                TestContainers.robolectricTestCipherBox());
        transportRef = new AtomicReference<>(request -> {
            throw new IOException("Offline");
        });
        container = new AppContainer(
                database,
                TestContainers.directExecutors(),
                clock,
                TestContainers.FIXED_CLOCK.getZone(),
                IdGenerator.UUID_V7,
                () -> context.getAssets().open(CatalogSeeder.ASSET_PATH),
                new UiPreferences(context.getSharedPreferences(UiPreferences.FILE_NAME, Context.MODE_PRIVATE)),
                RoutineReminderScheduler.noOpGateway(),
                tokenStore,
                request -> transportRef.get().execute(request),
                SyncScheduler.noOpGateway());
        container.start();
        currentUserId = container.users.ensureCurrentUser();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void publishTemplateRequiresAuthAndStripsWeightsAndNotesByDefault() throws Exception {
        String tplId = insertLocalTemplate("Push A", 80_000L, "Nota secreta", "Banco 3");

        try {
            container.sharing.publishTemplateSync(tplId, false, false, null);
            fail("Expected AUTH_REQUIRED");
        } catch (ShareException ex) {
            assertEquals(ShareFailure.AUTH_REQUIRED, ex.failure);
        }

        signInAsCurrentUser();
        AtomicReference<JSONObject> sentBody = new AtomicReference<>();
        AtomicBoolean refreshed = new AtomicBoolean(false);
        transportRef.set(request -> {
            try {
                if (request.url.endsWith("/api/v1/auth/refresh")) {
                    refreshed.set(true);
                    return new HttpResponse(200, authResponseJson("new-access", "new-refresh"));
                }
                if ("POST".equals(request.method) && request.url.endsWith("/api/v1/shares")) {
                    if ("Bearer access-1".equals(request.headers.get("Authorization"))) {
                        return new HttpResponse(401, "{\"code\":\"UNAUTHORIZED\"}");
                    }
                    sentBody.set(new JSONObject(request.jsonBody));
                    return new HttpResponse(201, shareSummaryJson(
                            "share-1", ShareKind.WORKOUT_TEMPLATE, tplId, "Push A", "ABCD2345", false, false, null));
                }
                throw new AssertionError("Unexpected request: " + request.method + " " + request.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        ShareLinkRecord record = container.sharing.publishTemplateSync(tplId, false, false, null);
        assertTrue(refreshed.get());
        assertEquals("ABCD2345", record.code);
        assertFalse(record.includePlannedWeights);
        assertFalse(record.includeNotes);

        JSONObject sentTemplate = sentBody.get().getJSONObject("template");
        assertTrue(sentTemplate.isNull("notes"));
        JSONObject sentEx = sentTemplate.getJSONArray("exercises").getJSONObject(0);
        assertTrue(sentEx.isNull("notes"));
        assertTrue(sentEx.getJSONArray("sets").getJSONObject(0).isNull("targetWeightGrams"));
    }

    @Test
    public void publishRoutineIncludesReferencedTemplatesAndListFiltersRevokedLinks() throws Exception {
        signInAsCurrentUser();
        String tplId = insertLocalTemplate("Upper", 60_000L, "Nota", null);
        String routineId = insertLocalRoutine("Ciclo A/B", tplId);

        AtomicReference<JSONObject> sentBody = new AtomicReference<>();
        transportRef.set(request -> {
            try {
                if ("POST".equals(request.method) && request.url.endsWith("/api/v1/shares")) {
                    sentBody.set(new JSONObject(request.jsonBody));
                    return new HttpResponse(201, shareSummaryJson(
                            "share-r1", ShareKind.ROUTINE, routineId, "Ciclo A/B", "WXYZ2345", true, true, null));
                }
                if ("GET".equals(request.method) && request.url.contains("/api/v1/shares")) {
                    JSONArray arr = new JSONArray();
                    arr.put(new JSONObject(shareSummaryJson(
                            "share-r1", ShareKind.ROUTINE, routineId, "Ciclo A/B", "WXYZ2345", true, true, null)));
                    arr.put(new JSONObject(shareSummaryJson(
                            "share-rev", ShareKind.ROUTINE, routineId, "Ciclo A/B", "ZZZZ2345", false, false,
                            "2026-09-21T11:00:00Z")));
                    return new HttpResponse(200, arr.toString());
                }
                if ("DELETE".equals(request.method) && request.url.endsWith("/api/v1/shares/share-r1")) {
                    return new HttpResponse(204, "");
                }
                throw new AssertionError("Unexpected request: " + request.method + " " + request.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        ShareLinkRecord created = container.sharing.publishRoutineSync(routineId, true, true, 7);
        assertEquals(ShareKind.ROUTINE, created.kind);
        JSONObject sentRoutine = sentBody.get().getJSONObject("routine");
        assertEquals(1, sentRoutine.getJSONArray("templates").length());
        assertEquals(60_000L, sentRoutine.getJSONArray("templates").getJSONObject(0)
                .getJSONArray("exercises").getJSONObject(0)
                .getJSONArray("sets").getJSONObject(0).getLong("targetWeightGrams"));

        List<ShareLinkRecord> active = container.sharing.listActiveSharesSync(ShareKind.ROUTINE, routineId);
        assertEquals(1, active.size());
        assertEquals("share-r1", active.get(0).id);

        container.sharing.revokeShareSync("share-r1");
    }

    @Test
    public void resolveShareWorksWithoutAccountAndMapsErrors() throws Exception {
        // Signed out user resolves a public share containing 1 catalog + 1 missing custom exercise
        SharedTemplateSnapshot remoteTpl = snapshotWithCatalogAndCustom("orig-tpl-1", "Push Custom");
        String resolvedJson = resolvedTemplateJson("ABCD2345", remoteTpl, false, false);

        transportRef.set(request -> {
            assertNull(request.headers.get("Authorization"));
            if (request.url.endsWith("/api/v1/shares/ABCD2345")) {
                return new HttpResponse(200, resolvedJson);
            }
            if (request.url.endsWith("/api/v1/shares/REV23456")) {
                return new HttpResponse(410, "{\"code\":\"SHARE_REVOKED\",\"detail\":\"Revoked\"}");
            }
            if (request.url.endsWith("/api/v1/shares/EXP23456")) {
                return new HttpResponse(410, "{\"code\":\"SHARE_EXPIRED\",\"detail\":\"Expired\"}");
            }
            if (request.url.endsWith("/api/v1/shares/M2345678")) {
                return new HttpResponse(404, "{\"code\":\"SHARE_NOT_FOUND\",\"detail\":\"Missing\"}");
            }
            throw new IOException("Offline");
        });

        ResolvedShare resolved = container.sharing.resolveShareSync("flowgym://share/abcd-2345");
        assertEquals("Push Custom", resolved.preview.title());
        assertEquals(Collections.singletonList("Voador autoral"), resolved.preview.newCustomExerciseNames());
        assertFalse(resolved.preview.includesPlannedWeights());

        assertFailure("rev23456", ShareFailure.REVOKED);
        assertFailure("exp23456", ShareFailure.EXPIRED);
        assertFailure("m2345678", ShareFailure.NOT_FOUND);
        assertFailure("bad", ShareFailure.INVALID_CODE);

        transportRef.set(request -> {
            throw new IOException("No network");
        });
        assertFailure("ABCD2345", ShareFailure.OFFLINE);
    }

    @Test
    public void importTemplateCreatesIndependentCopyAndDeduplicatesCustomExercise() throws Exception {
        // Local original template with the same ID as sourceTemplateId to prove independence
        String origId = insertLocalTemplate("Meu Push", 70_000L, null, null);
        SharedTemplateSnapshot remoteTpl = snapshotWithCatalogAndCustom(origId, "Push Compartilhado");
        String resolvedJson = resolvedTemplateJson("ABCD2345", remoteTpl, false, false);
        transportRef.set(request -> new HttpResponse(200, resolvedJson));

        ResolvedShare resolved = container.sharing.resolveShareSync("ABCD2345");
        ImportResult imported = container.sharing.importResolvedSync(resolved);

        assertEquals(ShareKind.WORKOUT_TEMPLATE, imported.kind);
        assertNotEquals(origId, imported.createdEntityId);
        assertEquals(1, imported.createdCustomExerciseCount);

        WorkoutTemplateEntity copy = database.templateDao().findById(imported.createdEntityId);
        assertNotNull(copy);
        assertEquals(TemplateOrigin.IMPORTED, copy.origin);
        assertEquals(origId, copy.originTemplateId);
        assertEquals(SyncStatus.PENDING, copy.syncStatus);
        assertNull(copy.serverVersion);

        List<TemplateExerciseEntity> exercises = database.templateDao().findExerciseEntities(copy.id);
        assertEquals(3, exercises.size());
        // Exercises 1 & 2 share the same newly created custom exercise
        assertEquals(exercises.get(1).exerciseId, exercises.get(2).exerciseId);
        ExerciseEntity customEx = database.exerciseDao().findOwnedById(exercises.get(1).exerciseId);
        assertNotNull(customEx);
        assertEquals(SyncStatus.PENDING, customEx.syncStatus);
        assertEquals(1, database.exerciseDao().findMuscles(customEx.id).size());

        // Soft-deleting original template does not affect the imported copy
        database.templateDao().softDelete(origId, clock.millis() + 1000L);
        WorkoutTemplateEntity stillHere = database.templateDao().findById(copy.id);
        assertNotNull(stillHere);
        assertEquals(3, database.templateDao().findExerciseEntities(copy.id).size());
    }

    @Test
    public void importRoutineCreatesInactiveRoutineWithRemappedImportedTemplates() throws Exception {
        SharedTemplateSnapshot tpl = snapshotWithCatalogAndCustom("src-t1", "Lower Compartilhado");
        SharedRoutineSnapshot routine = new SharedRoutineSnapshot(
                "src-r1",
                "Ciclo Lower",
                RoutineKind.CYCLE,
                Arrays.asList(
                        new SharedRoutineSlotSnapshot(0, 0, "Lower"),
                        new SharedRoutineSlotSnapshot(1, null, "Descanso")),
                Collections.singletonList(tpl));
        String resolvedJson = resolvedRoutineJson("WXYZ2345", routine);
        transportRef.set(request -> new HttpResponse(200, resolvedJson));

        ResolvedShare resolved = container.sharing.resolveShareSync("WXYZ2345");
        ImportResult imported = container.sharing.importResolvedSync(resolved);

        assertEquals(ShareKind.ROUTINE, imported.kind);
        assertNotEquals("src-r1", imported.createdEntityId);

        RoutineEntity savedRoutine = database.routineDao().findById(imported.createdEntityId);
        assertNotNull(savedRoutine);
        assertFalse(savedRoutine.isActive);
        assertEquals(SyncStatus.PENDING, savedRoutine.syncStatus);

        List<RoutineSlotEntity> slots = database.routineDao().findSlots(savedRoutine.id);
        assertEquals(2, slots.size());
        assertNotNull(slots.get(0).templateId);
        assertNotEquals("src-t1", slots.get(0).templateId);
        assertNull(slots.get(1).templateId);

        WorkoutTemplateEntity importedTpl = database.templateDao().findById(slots.get(0).templateId);
        assertNotNull(importedTpl);
        assertEquals(TemplateOrigin.IMPORTED, importedTpl.origin);
        assertEquals(SyncStatus.PENDING, importedTpl.syncStatus);
    }

    @Test
    public void listAllMySharesReturnsActiveExpiredAndRevokedWithoutFiltering() throws Exception {
        signInAsCurrentUser();
        String pastIso = clock.instant().minusSeconds(3600).toString();
        String futureIso = clock.instant().plusSeconds(3600).toString();

        JSONObject activeJson = new JSONObject(shareSummaryJson(
                "sh-active", ShareKind.WORKOUT_TEMPLATE, "tpl-1", "Push A", "ABCD2345", false, false, null));
        activeJson.put("expiresAt", futureIso);

        JSONObject expiredJson = new JSONObject(shareSummaryJson(
                "sh-expired", ShareKind.ROUTINE, "rot-1", "Upper/Lower", "EFGH2345", true, false, null));
        expiredJson.put("expiresAt", pastIso);

        JSONObject revokedJson = new JSONObject(shareSummaryJson(
                "sh-revoked", ShareKind.WORKOUT_TEMPLATE, "tpl-2", "Pull B", "JKLM2345", false, true, pastIso));

        JSONArray payload = new JSONArray();
        payload.put(activeJson);
        payload.put(expiredJson);
        payload.put(revokedJson);

        transportRef.set(request -> {
            if ("GET".equals(request.method) && request.url.endsWith("/api/v1/shares")) {
                return new HttpResponse(200, payload.toString());
            }
            throw new AssertionError("Unexpected request: " + request.method + " " + request.url);
        });

        List<ShareLinkRecord> all = container.sharing.listAllMySharesSync();
        assertEquals(3, all.size());
        assertEquals("sh-active", all.get(0).id);
        assertEquals("sh-expired", all.get(1).id);
        assertEquals("sh-revoked", all.get(2).id);

        List<ShareLinkRecord> onlyActive = container.sharing.listActiveSharesSync(null, null);
        assertEquals(1, onlyActive.size());
        assertEquals("sh-active", onlyActive.get(0).id);
    }

    @Test
    public void clearsTokenStoreWhenRefreshFailsWith401Or403() {
        signInAsCurrentUser();
        transportRef.set(request -> {
            if (request.url.endsWith("/api/v1/shares")) {
                return new HttpResponse(401, "{\"code\":\"UNAUTHORIZED\"}");
            }
            if (request.url.endsWith("/api/v1/auth/refresh")) {
                return new HttpResponse(401, "{\"code\":\"REFRESH_REVOKED\"}");
            }
            throw new AssertionError("Unexpected request: " + request.method + " " + request.url);
        });

        try {
            container.sharing.listAllMySharesSync();
            fail("Expected AUTH_REQUIRED");
        } catch (ShareException ex) {
            assertEquals(ShareFailure.AUTH_REQUIRED, ex.failure);
        }
        assertNull("Expired/revoked session must be cleared from tokenStore after 401 refresh failure",
                tokenStore.load());
    }

    @Test
    public void mapsPayloadTooLargeActiveLimitAndRateLimitedFailures() {
        signInAsCurrentUser();
        String tplId = insertLocalTemplate("Treino Pesado", 80_000L, null, null);

        transportRef.set(request -> new HttpResponse(
                413, "{\"code\":\"SHARE_PAYLOAD_TOO_LARGE\",\"detail\":\"Too big\"}"));
        try {
            container.sharing.publishTemplateSync(tplId, false, false, null);
            fail("Expected PAYLOAD_TOO_LARGE");
        } catch (ShareException ex) {
            assertEquals(ShareFailure.PAYLOAD_TOO_LARGE, ex.failure);
        }

        transportRef.set(request -> new HttpResponse(
                429, "{\"code\":\"ACTIVE_SHARE_LIMIT_REACHED\",\"detail\":\"Quota\"}"));
        try {
            container.sharing.publishTemplateSync(tplId, false, false, null);
            fail("Expected ACTIVE_LIMIT_REACHED");
        } catch (ShareException ex) {
            assertEquals(ShareFailure.ACTIVE_LIMIT_REACHED, ex.failure);
        }

        transportRef.set(request -> new HttpResponse(
                429, "{\"code\":\"RATE_LIMIT_EXCEEDED\",\"detail\":\"Throttle\"}"));
        assertFailure("ABCD2345", ShareFailure.RATE_LIMITED);
    }

    private void assertFailure(String rawInput, ShareFailure expected) {
        try {
            container.sharing.resolveShareSync(rawInput);
            fail("Expected " + expected);
        } catch (ShareException ex) {
            assertEquals(expected, ex.failure);
        }
    }

    private void signInAsCurrentUser() {
        tokenStore.save(new AuthSession(
                currentUserId,
                "athlete@flowgym.app",
                "Thiago",
                "access-1",
                "refresh-1",
                clock.millis() + 60_000L,
                "Pixel",
                "https://api.flowgym.app"));
    }

    private String insertLocalTemplate(String name, Long weightG, String tplNotes, String exNotes) {
        String tplId = IdGenerator.UUID_V7.newId();
        String exId = database.exerciseDao().findSystemExercisesWithCode().get(0).id;
        WorkoutTemplateEntity root = new WorkoutTemplateEntity();
        root.id = tplId;
        root.ownerUserId = currentUserId;
        root.name = name;
        root.notes = tplNotes;
        root.origin = TemplateOrigin.CREATED;
        root.createdAt = clock.millis();
        root.updatedAt = clock.millis();
        root.syncStatus = SyncStatus.PENDING;

        TemplateExerciseEntity te = new TemplateExerciseEntity();
        te.id = IdGenerator.UUID_V7.newId();
        te.templateId = tplId;
        te.exerciseId = exId;
        te.position = 0;
        te.restSeconds = 90;
        te.notes = exNotes;
        te.sideMode = SideMode.COMBINED;

        TemplateSetEntity set = new TemplateSetEntity();
        set.id = IdGenerator.UUID_V7.newId();
        set.templateExerciseId = te.id;
        set.position = 0;
        set.targetRepsMin = 8;
        set.targetRepsMax = 10;
        set.targetWeightGrams = weightG;

        database.templateDao().saveAggregate(
                root, true, Collections.singletonList(te), Collections.singletonList(set));
        return tplId;
    }

    private String insertLocalRoutine(String name, String tplId) {
        String routineId = IdGenerator.UUID_V7.newId();
        RoutineEntity routine = new RoutineEntity();
        routine.id = routineId;
        routine.ownerUserId = currentUserId;
        routine.name = name;
        routine.kind = RoutineKind.CYCLE;
        routine.anchorDate = "2026-09-21";
        routine.isActive = false;
        routine.createdAt = clock.millis();
        routine.updatedAt = clock.millis();
        routine.syncStatus = SyncStatus.PENDING;
        database.routineDao().insertRoutine(routine);

        RoutineSlotEntity s0 = new RoutineSlotEntity();
        s0.id = IdGenerator.UUID_V7.newId();
        s0.routineId = routineId;
        s0.dayIndex = 0;
        s0.templateId = tplId;
        s0.label = "Dia A";

        RoutineSlotEntity s1 = new RoutineSlotEntity();
        s1.id = IdGenerator.UUID_V7.newId();
        s1.routineId = routineId;
        s1.dayIndex = 1;
        s1.templateId = null;
        s1.label = "Descanso";

        database.routineDao().insertSlots(Arrays.asList(s0, s1));
        return routineId;
    }

    private static SharedTemplateSnapshot snapshotWithCatalogAndCustom(String sourceTplId, String name) {
        SharedExerciseSpec catalogBench = new SharedExerciseSpec(
                "barbell_bench_press",
                "Supino reto com barra",
                TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL,
                1,
                Laterality.BILATERAL,
                Collections.singletonList("chest.middle"),
                Collections.emptyList(),
                Collections.singletonList("barbell"),
                null, null, null, null);
        SharedExerciseSpec customFly = new SharedExerciseSpec(
                null,
                "Voador autoral",
                TrackingType.WEIGHT_REPS,
                LoadBasis.PER_IMPLEMENT,
                2,
                Laterality.BILATERAL,
                Collections.singletonList("chest.middle"),
                Collections.emptyList(),
                Collections.singletonList("dumbbell"),
                "Desc", "Passo 1", null, null);
        return new SharedTemplateSnapshot(
                sourceTplId,
                name,
                "Peito",
                null,
                Collections.singletonList(new SharedGroupSnapshot("A", "SS", 120, 0)),
                Arrays.asList(
                        new SharedTemplateExerciseSnapshot(
                                0, 0, 90, null, SideMode.COMBINED, "PIR", catalogBench,
                                Collections.singletonList(new SharedSetSnapshot(0, 10, 10, null, null, 90, null))),
                        new SharedTemplateExerciseSnapshot(
                                1, 0, 90, null, SideMode.COMBINED, null, customFly,
                                Collections.singletonList(new SharedSetSnapshot(0, 12, 12, null, null, 90, "D"))),
                        new SharedTemplateExerciseSnapshot(
                                2, null, 60, null, SideMode.COMBINED, null, customFly,
                                Collections.singletonList(new SharedSetSnapshot(0, 15, 15, null, null, 60, null)))));
    }

    private static String shareSummaryJson(
            String id, ShareKind kind, String sourceId, String title,
            String code, boolean weights, boolean notes, String revokedAt) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("kind", kind.name());
        obj.put("sourceId", sourceId);
        obj.put("title", title);
        obj.put("code", code);
        obj.put("token", "tok-" + code);
        obj.put("shareUrl", "https://flowgym.app/s/" + code);
        obj.put("deepLinkUrl", "flowgym://share/" + code);
        obj.put("includePlannedWeights", weights);
        obj.put("includeNotes", notes);
        obj.put("createdAt", "2026-09-21T12:00:00Z");
        obj.put("expiresAt", JSONObject.NULL);
        obj.put("revokedAt", revokedAt == null ? JSONObject.NULL : revokedAt);
        return obj.toString();
    }

    private static String resolvedTemplateJson(
            String code, SharedTemplateSnapshot tpl, boolean weights, boolean notes) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("kind", ShareKind.WORKOUT_TEMPLATE.name());
        obj.put("code", code);
        obj.put("title", tpl.name());
        obj.put("includePlannedWeights", weights);
        obj.put("includeNotes", notes);
        obj.put("createdAt", "2026-09-21T12:00:00Z");
        obj.put("expiresAt", JSONObject.NULL);
        obj.put("template", ShareJsonCodec.encodeTemplate(tpl));
        obj.put("routine", JSONObject.NULL);
        return obj.toString();
    }

    private static String resolvedRoutineJson(String code, SharedRoutineSnapshot routine) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("kind", ShareKind.ROUTINE.name());
        obj.put("code", code);
        obj.put("title", routine.name());
        obj.put("includePlannedWeights", false);
        obj.put("includeNotes", false);
        obj.put("createdAt", "2026-09-21T12:00:00Z");
        obj.put("expiresAt", JSONObject.NULL);
        obj.put("template", JSONObject.NULL);
        obj.put("routine", ShareJsonCodec.encodeRoutine(routine));
        return obj.toString();
    }

    private static String authResponseJson(String access, String refresh) throws Exception {
        JSONObject user = new JSONObject();
        user.put("id", "u1");
        user.put("email", "athlete@flowgym.app");
        user.put("displayName", "Thiago");
        JSONObject obj = new JSONObject();
        obj.put("accessToken", access);
        obj.put("refreshToken", refresh);
        obj.put("expiresInSeconds", 900);
        obj.put("user", user);
        return obj.toString();
    }

    @Test
    public void resolveShareMapsMalformedRemotePayloadsToServerErrorInsteadOfOffline() throws Exception {
        String validJson = resolvedTemplateJson(
                "ABCD2345",
                snapshotWithCatalogAndCustom("orig-1", "Push Valid"),
                false,
                false);

        transportRef.set(request -> new HttpResponse(200, "<html>not json</html>"));
        assertFailure("ABCD2345", ShareFailure.SERVER_ERROR);

        JSONObject badEnum = new JSONObject(validJson);
        badEnum.put("kind", "BOGUS_KIND");
        transportRef.set(request -> new HttpResponse(200, badEnum.toString()));
        assertFailure("ABCD2345", ShareFailure.SERVER_ERROR);

        JSONObject badTimestamp = new JSONObject(validJson);
        badTimestamp.put("createdAt", "not-an-iso-timestamp");
        transportRef.set(request -> new HttpResponse(200, badTimestamp.toString()));
        assertFailure("ABCD2345", ShareFailure.SERVER_ERROR);

        JSONObject nullTemplateName = new JSONObject(validJson);
        nullTemplateName.getJSONObject("template").put("name", JSONObject.NULL);
        transportRef.set(request -> new HttpResponse(200, nullTemplateName.toString()));
        assertFailure("ABCD2345", ShareFailure.SERVER_ERROR);

        JSONObject invertedReps = new JSONObject(validJson);
        JSONObject badSet = invertedReps.getJSONObject("template")
                .getJSONArray("exercises").getJSONObject(0)
                .getJSONArray("sets").getJSONObject(0);
        badSet.put("targetRepsMin", 12);
        badSet.put("targetRepsMax", 8);
        transportRef.set(request -> new HttpResponse(200, invertedReps.toString()));
        assertFailure("ABCD2345", ShareFailure.SERVER_ERROR);
    }

    @Test
    public void importTemplateEnforcesTechniqueScopeAndIgnoresOtherUsersCustomTechniques()
            throws Exception {
        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO training_technique (id, owner_user_id, code, name, scope,"
                        + " counts_as_working_set, sort_order, is_active, created_at, updated_at)"
                        + " VALUES ('tech-other-set', 'other-user', 'OTHSET', 'Custom Alheia',"
                        + " 'SET', 1, 99, 1, 0, 0)");

        SharedExerciseSpec catalogBench = new SharedExerciseSpec(
                "barbell_bench_press",
                "Supino reto com barra",
                TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL,
                1,
                Laterality.BILATERAL,
                Collections.singletonList("chest.middle"),
                Collections.emptyList(),
                Collections.singletonList("barbell"),
                null, null, null, null);
        SharedTemplateSnapshot tpl = new SharedTemplateSnapshot(
                "src-scope",
                "Treino Escopo",
                null,
                null,
                Arrays.asList(
                        new SharedGroupSnapshot("A", "SS", 120, 0),
                        new SharedGroupSnapshot("B", "AQ", 90, 1)),
                Arrays.asList(
                        new SharedTemplateExerciseSnapshot(
                                0, 0, 90, null, SideMode.COMBINED, "PIR", catalogBench,
                                Arrays.asList(
                                        new SharedSetSnapshot(0, 8, 10, null, null, 90, "AQ"),
                                        new SharedSetSnapshot(1, 8, 10, null, null, 90, "SS"),
                                        new SharedSetSnapshot(2, 8, 10, null, null, 90, "OTHSET"))),
                        new SharedTemplateExerciseSnapshot(
                                1, 1, 90, null, SideMode.COMBINED, "AQ", catalogBench,
                                Collections.singletonList(
                                        new SharedSetSnapshot(0, 10, 10, null, null, 90, null)))));

        String resolvedJson = resolvedTemplateJson("SCEP2345", tpl, false, false);
        transportRef.set(request -> new HttpResponse(200, resolvedJson));

        ResolvedShare resolved = container.sharing.resolveShareSync("SCEP2345");
        ImportResult imported = container.sharing.importResolvedSync(resolved);

        List<TemplateGroupRow> groups = database.templateDao().findGroups(imported.createdEntityId);
        assertEquals(2, groups.size());
        assertNotNull("Valid GROUP technique 'SS' must link", groups.get(0).techniqueId);
        assertNull("SET technique 'AQ' must NOT link onto a group", groups.get(1).techniqueId);

        List<TemplateExerciseEntity> exercises = database.templateDao()
                .findExerciseEntities(imported.createdEntityId);
        assertEquals(2, exercises.size());
        assertNotNull("Valid EXERCISE technique 'PIR' must link", exercises.get(0).techniqueId);
        assertNull("SET technique 'AQ' must NOT link onto an exercise",
                exercises.get(1).techniqueId);

        List<TemplateSetEntity> sets = database.templateDao().findSets(imported.createdEntityId);
        assertEquals(4, sets.size());
        assertNotNull("Valid SET technique 'AQ' must link", sets.get(0).techniqueId);
        assertNull("GROUP technique 'SS' must NOT link onto a set", sets.get(1).techniqueId);
        assertNull("Another user's custom technique 'OTHSET' must NOT link", sets.get(2).techniqueId);
    }

    @Test
    public void publishTemplateSanitizesCorruptLocalSetBoundsInsteadOfCrashing() throws Exception {
        String tplId = insertLocalTemplate("Push Corrompido", 70_000L, null, null);
        String exRowId = database.templateDao().findExerciseEntities(tplId).get(0).id;
        database.getOpenHelper().getWritableDatabase().execSQL(
                "INSERT INTO template_set (id, template_exercise_id, position,"
                        + " target_reps_min, target_reps_max, target_weight_g, rest_seconds)"
                        + " VALUES ('corrupt-tpl-set', '" + exRowId + "', 1, 12, 8, 2000000, -10)");

        signInAsCurrentUser();
        String okSummary = shareSummaryJson(
                "sh-clean", ShareKind.WORKOUT_TEMPLATE, tplId, "Push Corrompido",
                "CLN23456", true, false, null);
        AtomicReference<String> sentBody = new AtomicReference<>();
        transportRef.set(request -> {
            sentBody.set(request.jsonBody);
            return new HttpResponse(201, okSummary);
        });

        ShareLinkRecord record = container.sharing.publishTemplateSync(tplId, true, false, null);
        assertEquals("CLN23456", record.code);

        JSONObject sent = new JSONObject(sentBody.get());
        JSONArray sentSets = sent.getJSONObject("template")
                .getJSONArray("exercises").getJSONObject(0)
                .getJSONArray("sets");
        assertEquals(2, sentSets.length());

        JSONObject validSet = sentSets.getJSONObject(0);
        assertEquals(70_000L, validSet.getLong("targetWeightGrams"));
        assertEquals(8, validSet.getInt("targetRepsMin"));
        assertEquals(10, validSet.getInt("targetRepsMax"));

        JSONObject sanitizedSet = sentSets.getJSONObject(1);
        assertTrue(sanitizedSet.isNull("targetWeightGrams"));
        assertTrue(sanitizedSet.isNull("targetRepsMin"));
        assertTrue(sanitizedSet.isNull("targetRepsMax"));
        assertTrue(sanitizedSet.isNull("restSeconds"));
    }
}
