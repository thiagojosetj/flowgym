package io.github.thiagojosetj.gym.data.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStateEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.HttpTransport;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.sync.ConflictStrategy;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SyncEngineTest {

    private static final String USER_ID = "user-sync-1";

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private Context context;
    private AppDatabase database;
    private MutableClock clock;
    private SecureTokenStore tokenStore;
    private CatalogSeeder catalogSeeder;

    @Before
    public void setUp() throws Exception {
        context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        clock = new MutableClock(TestContainers.FIXED_CLOCK.instant());
        tokenStore = new SecureTokenStore(
                new File(temp.getRoot(), "tokens.enc"),
                TestContainers.robolectricTestCipherBox());
        catalogSeeder = new CatalogSeeder(
                database,
                () -> context.getAssets().open(CatalogSeeder.ASSET_PATH),
                clock);
        catalogSeeder.seedIfNeeded();

        UserProfileEntity user = new UserProfileEntity();
        user.id = USER_ID;
        user.isLocal = false;
        user.remoteUserId = USER_ID;
        user.createdAt = clock.millis();
        user.updatedAt = clock.millis();
        database.userProfileDao().insert(user);
        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CURRENT_USER_ID, USER_ID));
        tokenStore.save(new AuthSession(USER_ID, "a@b.c", "Thiago", "acc-1", "ref-1",
                clock.millis() + 600_000L, "Galaxy S24", "https://api.flowgym.test"));
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void pushesBeforePullingAndExcludesActiveSessions() throws Exception {
        WorkoutTemplateEntity tpl = insertTemplate("tpl-1", "Push A", SyncStatus.PENDING, null, 1000L);
        WorkoutSessionEntity active = insertSession("sess-active", SessionStatus.ACTIVE, SyncStatus.PENDING, 1000L);
        WorkoutSessionEntity done = insertSession("sess-done", SessionStatus.COMPLETED, SyncStatus.PENDING, 1000L);

        List<String> callOrder = new ArrayList<>();
        List<String> pushedIds = new ArrayList<>();

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/push")) {
                callOrder.add("PUSH");
                JSONArray changes = new JSONObject(req.jsonBody).getJSONArray("changes");
                JSONArray results = new JSONArray();
                for (int i = 0; i < changes.length(); i++) {
                    JSONObject c = changes.getJSONObject(i);
                    pushedIds.add(c.getString("id"));
                    results.put(new JSONObject()
                            .put("type", c.getString("type"))
                            .put("id", c.getString("id"))
                            .put("status", "ACCEPTED")
                            .put("serverVersion", 1L)
                            .put("serverUpdatedAt", "2026-09-21T12:00:00Z"));
                }
                return new HttpResponse(200, new JSONObject().put("results", results).toString());
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                callOrder.add("PULL");
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":5,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.SUCCESS, res.outcome);
        assertEquals(List.of("PUSH", "PULL"), callOrder);
        assertTrue(pushedIds.contains(tpl.id));
        assertTrue(pushedIds.contains(done.id));
        assertFalse("ACTIVE session must never be pushed", pushedIds.contains(active.id));

        assertEquals(SyncStatus.SYNCED, database.syncDao().findTemplateAny(tpl.id, USER_ID).syncStatus);
        assertEquals(SyncStatus.SYNCED, database.syncDao().findSessionAny(done.id, USER_ID).syncStatus);
        assertEquals(SyncStatus.PENDING, database.syncDao().findSessionAny(active.id, USER_ID).syncStatus);
    }

    @Test
    public void keepsRecordPendingWhenLocalUpdatedAtAdvancesDuringInFlightPush() throws Exception {
        insertTemplate("tpl-inflight", "Push A", SyncStatus.PENDING, null, 1000L);

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/push")) {
                // Simulate the user editing the template while the push HTTP call is in flight.
                WorkoutTemplateEntity editing = database.syncDao().findTemplateAny("tpl-inflight", USER_ID);
                editing.name = "Push A Editado";
                editing.updatedAt = 2000L;
                database.syncDao().updateTemplate(editing);

                return new HttpResponse(200, "{\"results\":[{\"type\":\"workout_template\","
                        + "\"id\":\"tpl-inflight\",\"status\":\"ACCEPTED\",\"serverVersion\":1,"
                        + "\"serverUpdatedAt\":\"2026-09-21T12:00:00Z\"}]}");
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":1,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":true}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.SUCCESS, res.outcome);

        WorkoutTemplateEntity after = database.syncDao().findTemplateAny("tpl-inflight", USER_ID);
        assertEquals(SyncStatus.PENDING, after.syncStatus);
        assertEquals(Long.valueOf(1L), after.serverVersion);
    }

    @Test
    public void templateConflictCreatesNonDestructiveCopyAndPreservesServerCanonicalVersion() throws Exception {
        insertTemplate("tpl-c", "Push Local", SyncStatus.PENDING, 1L, 1000L);
        AtomicInteger pushRound = new AtomicInteger();

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/push")) {
                int round = pushRound.incrementAndGet();
                JSONArray changes = new JSONObject(req.jsonBody).getJSONArray("changes");
                if (round == 1) {
                    JSONObject serverPayload = new JSONObject()
                            .put("id", "tpl-c")
                            .put("name", "Push Servidor")
                            .put("sortOrder", 0)
                            .put("origin", "CREATED")
                            .put("createdAt", 1000L)
                            .put("updatedAt", 1500L)
                            .put("groups", new JSONArray())
                            .put("exercises", new JSONArray())
                            .put("sets", new JSONArray());
                    JSONObject serverRecord = new JSONObject()
                            .put("type", "workout_template")
                            .put("id", "tpl-c")
                            .put("serverVersion", 2L)
                            .put("updatedAt", "2026-09-21T12:05:00Z")
                            .put("deleted", false)
                            .put("payload", serverPayload);
                    JSONObject item = new JSONObject()
                            .put("type", "workout_template")
                            .put("id", "tpl-c")
                            .put("status", "CONFLICT")
                            .put("serverVersion", 2L)
                            .put("serverUpdatedAt", "2026-09-21T12:05:00Z")
                            .put("serverRecord", serverRecord);
                    return new HttpResponse(200, new JSONObject().put("results", new JSONArray().put(item)).toString());
                }
                // Follow-up push uploads the generated conflict copy
                JSONObject copyChange = changes.getJSONObject(0);
                JSONObject ok = new JSONObject()
                        .put("type", copyChange.getString("type"))
                        .put("id", copyChange.getString("id"))
                        .put("status", "ACCEPTED")
                        .put("serverVersion", 1L)
                        .put("serverUpdatedAt", "2026-09-21T12:06:00Z");
                return new HttpResponse(200, new JSONObject().put("results", new JSONArray().put(ok)).toString());
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":9,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.SUCCESS, res.outcome);
        assertEquals(2, pushRound.get());

        List<WorkoutTemplateEntity> all = database.syncDao().findAllTemplates(USER_ID);
        assertEquals(2, all.size());
        WorkoutTemplateEntity canonical = database.syncDao().findTemplateAny("tpl-c", USER_ID);
        assertEquals("Push Servidor", canonical.name);
        assertEquals(SyncStatus.SYNCED, canonical.syncStatus);
        assertEquals(Long.valueOf(2L), canonical.serverVersion);

        WorkoutTemplateEntity conflictCopy = all.stream()
                .filter(t -> !"tpl-c".equals(t.id))
                .findFirst()
                .orElseThrow();
        assertEquals("Push Local (conflito — Galaxy S24)", conflictCopy.name);
        assertEquals(SyncStatus.SYNCED, conflictCopy.syncStatus);

        List<SyncConflictEntity> conflicts = database.syncDao().findUnresolvedConflicts(USER_ID);
        assertEquals(1, conflicts.size());
        assertEquals(ConflictStrategy.CONFLICT_COPY.name(), conflicts.get(0).strategy);
    }

    @Test
    public void sessionConflictArchivesLosingCopyInSyncConflictWithoutDuplicatingSession() throws Exception {
        insertSession("sess-c", SessionStatus.COMPLETED, SyncStatus.PENDING, 1000L);

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/push")) {
                JSONObject serverPayload = new JSONObject()
                        .put("id", "sess-c")
                        .put("name", "Sessão Servidor")
                        .put("status", "COMPLETED")
                        .put("startedAt", 1000L)
                        .put("endedAt", 3000L)
                        .put("timeZone", "UTC")
                        .put("localDate", "2026-09-21")
                        .put("totalPausedMs", 0L)
                        .put("createdAt", 1000L)
                        .put("updatedAt", 3000L)
                        .put("pauses", new JSONArray())
                        .put("groups", new JSONArray())
                        .put("exercises", new JSONArray())
                        .put("sets", new JSONArray());
                JSONObject serverRecord = new JSONObject()
                        .put("type", "workout_session")
                        .put("id", "sess-c")
                        .put("serverVersion", 2L)
                        .put("updatedAt", "2026-09-21T12:05:00Z")
                        .put("deleted", false)
                        .put("payload", serverPayload);
                JSONObject item = new JSONObject()
                        .put("type", "workout_session")
                        .put("id", "sess-c")
                        .put("status", "CONFLICT")
                        .put("serverVersion", 2L)
                        .put("serverUpdatedAt", "2026-09-21T12:05:00Z")
                        .put("serverRecord", serverRecord);
                return new HttpResponse(200, new JSONObject().put("results", new JSONArray().put(item)).toString());
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":4,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.SUCCESS, res.outcome);

        // Never duplicate sessions into workout_session (would double stats/volume).
        assertEquals(1, database.syncDao().findAllFinishedSessions(USER_ID).size());
        assertEquals("Sessão Servidor", database.syncDao().findSessionAny("sess-c", USER_ID).name);

        List<SyncConflictEntity> conflicts = database.syncDao().findUnresolvedConflicts(USER_ID);
        assertEquals(1, conflicts.size());
        assertEquals(ConflictStrategy.SERVER_WINS_ARCHIVE_LOCAL.name(), conflicts.get(0).strategy);
        assertNotNull(conflicts.get(0).localPayload);
        assertTrue(conflicts.get(0).localPayload.contains("sess-c"));
    }

    @Test
    public void bodyMeasurementConflictWarningIsArchivedAndResyncPurgesDeletedSyncedRecords() throws Exception {
        // Seed a body measurement pending push + an already synced template that was purged >90d ago.
        BodyMeasurementEntity bm = new BodyMeasurementEntity();
        bm.id = "bm-1";
        bm.ownerUserId = USER_ID;
        bm.measuredAt = 1000L;
        bm.localDate = "2026-09-21";
        bm.createdAt = 1000L;
        bm.updatedAt = 1000L;
        bm.syncStatus = SyncStatus.PENDING;
        database.syncDao().insertBodyMeasurement(bm);
        database.bodyMeasurementDao().insertDefinitionIfAbsent(
                new BodyMetricDefinitionEntity(BodyMetricDefinitionEntity.BODY_WEIGHT_ID,
                        BodyMetricDefinitionEntity.CODE_BODY_WEIGHT,
                        BodyMetricDefinitionEntity.NAME_BODY_WEIGHT,
                        BodyMetricDefinitionEntity.UNIT_GRAMS, 0));
        BodyMetricValueEntity val = new BodyMetricValueEntity();
        val.id = "bmv-1";
        val.measurementId = "bm-1";
        val.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
        val.value = 80000.0;
        database.bodyMeasurementDao().insertMetricValue(val);

        insertTemplate("tpl-purged", "Purged", SyncStatus.SYNCED, 1L, 1000L);
        SyncStateEntity oldCursor = new SyncStateEntity();
        oldCursor.scope = SyncEngine.scopeFor(USER_ID);
        oldCursor.cursor = 10L;
        oldCursor.updatedAt = 1000L;
        database.syncDao().upsertState(oldCursor);

        List<Long> pullCursors = new ArrayList<>();
        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/push")) {
                return new HttpResponse(200, "{\"results\":[{\"type\":\"body_measurement\",\"id\":\"bm-1\","
                        + "\"status\":\"ACCEPTED_WITH_CONFLICT_WARNING\",\"serverVersion\":3,"
                        + "\"previousServerVersion\":2,\"serverUpdatedAt\":\"2026-09-21T12:00:00Z\"}]}");
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                if (req.url.contains("cursor=10")) {
                    pullCursors.add(10L);
                    return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":0,\"hasMore\":false,"
                            + "\"resyncRequired\":true,\"fullSnapshot\":false}");
                }
                pullCursors.add(0L);
                JSONObject bmPayload = SyncAggregateCodec.encodeBodyMeasurement(
                        database.syncDao(), database.syncDao().findBodyMeasurementAny("bm-1", USER_ID));
                JSONObject rec = new JSONObject()
                        .put("type", "body_measurement")
                        .put("id", "bm-1")
                        .put("serverVersion", 3L)
                        .put("updatedAt", "2026-09-21T12:00:00Z")
                        .put("deleted", false)
                        .put("payload", bmPayload);
                return new HttpResponse(200, new JSONObject()
                        .put("changes", new JSONArray().put(rec))
                        .put("nextCursor", 25L)
                        .put("hasMore", false)
                        .put("resyncRequired", false)
                        .put("fullSnapshot", true)
                        .toString());
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.SUCCESS, res.outcome);
        assertEquals(List.of(10L, 0L), pullCursors);
        assertNull("SYNCED record absent from full snapshot must be purged",
                database.syncDao().findTemplateAny("tpl-purged", USER_ID));
        assertEquals(25L, database.syncDao().findState(SyncEngine.scopeFor(USER_ID)).cursor);
        assertEquals(1, database.syncDao().countUnresolvedConflicts(USER_ID));
        assertEquals(ConflictStrategy.LWW_WITH_WARNING.name(),
                database.syncDao().findUnresolvedConflicts(USER_ID).get(0).strategy);
    }

    @Test
    public void refreshesAccessTokenOn401AndClearsSessionWhenRefreshFails() throws Exception {
        insertTemplate("tpl-auth", "Push", SyncStatus.PENDING, null, 1000L);
        AtomicInteger pushAttempt = new AtomicInteger();

        SyncEngine refreshingEngine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/push")) {
                if (pushAttempt.incrementAndGet() == 1) {
                    return new HttpResponse(401, "{\"code\":\"UNAUTHORIZED\"}");
                }
                assertEquals("Bearer acc-refreshed", req.headers.get("Authorization"));
                return new HttpResponse(200, "{\"results\":[{\"type\":\"workout_template\",\"id\":\"tpl-auth\","
                        + "\"status\":\"ACCEPTED\",\"serverVersion\":1,\"serverUpdatedAt\":\"2026-09-21T12:00:00Z\"}]}");
            }
            if (req.url.contains("/api/v1/auth/refresh")) {
                return new HttpResponse(200, "{\"tokenType\":\"Bearer\",\"accessToken\":\"acc-refreshed\","
                        + "\"refreshToken\":\"ref-2\",\"expiresInSeconds\":900,"
                        + "\"user\":{\"id\":\"" + USER_ID + "\",\"email\":\"a@b.c\",\"displayName\":\"Thiago\"}}");
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":1,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        assertEquals(SyncEngine.Outcome.SUCCESS, refreshingEngine.syncNow().outcome);
        assertEquals("acc-refreshed", tokenStore.load().accessToken);
        assertEquals("ref-2", tokenStore.load().refreshToken);

        // Now expire token + reject refresh -> AUTH_EXPIRED must clear tokenStore
        insertTemplate("tpl-auth-2", "Push 2", SyncStatus.PENDING, null, 2000L);
        SyncEngine expiredEngine = engineFor(req -> new HttpResponse(401, "{\"code\":\"REFRESH_REVOKED\"}"));
        assertEquals(SyncEngine.Outcome.AUTH_EXPIRED, expiredEngine.syncNow().outcome);
        assertNull(tokenStore.load());
    }

    @Test
    public void updatesCatalogFromServerWhilePreservingCustomExercises() throws Exception {
        // Insert a custom user exercise and set catalog version lower than 3 so server catalog applies.
        io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity custom =
                new io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity();
        custom.id = "custom-ex-1";
        custom.ownerUserId = USER_ID;
        custom.name = "Meu Supino";
        custom.searchText = "meu supino";
        custom.createdAt = 1000L;
        custom.updatedAt = 1000L;
        custom.syncStatus = SyncStatus.SYNCED;
        database.syncDao().insertExercise(custom);
        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CATALOG_VERSION, "2"));

        String catalogJson = readAsset(context, CatalogSeeder.ASSET_PATH);
        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/pull")) {
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":1,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            if (req.url.contains("/api/v1/catalog")) {
                JSONObject resp = new JSONObject()
                        .put("version", 3)
                        .put("upToDate", false)
                        .put("checksum", "sha")
                        .put("catalog", new JSONObject(catalogJson));
                return new HttpResponse(200, resp.toString());
            }
            return new HttpResponse(200, "{\"results\":[]}");
        });

        assertEquals(SyncEngine.Outcome.SUCCESS, engine.syncNow().outcome);
        assertEquals("3", database.metadataDao().get(AppMetadataEntity.KEY_CATALOG_VERSION));
        assertNotNull("Custom user exercise must survive remote catalog update",
                database.syncDao().findExerciseAny("custom-ex-1"));
    }

    @Test
    public void abortsWithRetryWhenServerRepeatedlyRequiresFullResync() throws Exception {
        insertTemplate("tpl-keep", "Manter", SyncStatus.SYNCED, 1L, 1000L);
        seedCursor(10L);
        List<Long> pullCursors = new ArrayList<>();

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/pull")) {
                pullCursors.add(extractCursor(req.url));
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":0,\"hasMore\":false,"
                        + "\"resyncRequired\":true,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.RETRY_TRANSIENT, res.outcome);
        assertEquals(List.of(10L, 0L), pullCursors);
        assertEquals(10L, database.syncDao().findState(SyncEngine.scopeFor(USER_ID)).cursor);
        assertNotNull(database.syncDao().findTemplateAny("tpl-keep", USER_ID));
    }

    @Test
    public void refusesPartialFullSnapshotToAvoidDeletingSyncedRecords() throws Exception {
        insertTemplate("tpl-keep-snap", "Manter Snapshot", SyncStatus.SYNCED, 1L, 1000L);
        AtomicInteger pullCalls = new AtomicInteger();

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/pull")) {
                pullCalls.incrementAndGet();
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":5,\"hasMore\":true,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":true}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.RETRY_TRANSIENT, res.outcome);
        assertEquals(1, pullCalls.get());
        assertNotNull("Partial snapshot must never trigger deletion reconciliation",
                database.syncDao().findTemplateAny("tpl-keep-snap", USER_ID));
    }

    @Test
    public void abortsWithRetryWhenPullCursorDoesNotAdvanceOrRegresses() throws Exception {
        seedCursor(10L);
        AtomicInteger stalledCalls = new AtomicInteger();

        SyncEngine stalledEngine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/pull")) {
                stalledCalls.incrementAndGet();
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":10,\"hasMore\":true,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        assertEquals(SyncEngine.Outcome.RETRY_TRANSIENT, stalledEngine.syncNow().outcome);
        assertEquals(1, stalledCalls.get());
        assertEquals(10L, database.syncDao().findState(SyncEngine.scopeFor(USER_ID)).cursor);

        AtomicInteger regressedCalls = new AtomicInteger();
        SyncEngine regressedEngine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/pull")) {
                regressedCalls.incrementAndGet();
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":4,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        assertEquals(SyncEngine.Outcome.RETRY_TRANSIENT, regressedEngine.syncNow().outcome);
        assertEquals(1, regressedCalls.get());
        assertEquals(10L, database.syncDao().findState(SyncEngine.scopeFor(USER_ID)).cursor);
    }

    @Test
    public void capsPullPagesPerCycleAndPersistsCursorProgress() throws Exception {
        AtomicInteger pullCalls = new AtomicInteger();
        List<Long> requestedCursors = new ArrayList<>();

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/pull")) {
                int page = pullCalls.incrementAndGet();
                requestedCursors.add(extractCursor(req.url));
                if (page > 5) {
                    throw new AssertionError("Pull loop exceeded safety bound without stopping");
                }
                long nextCursor = page * 10L;
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":" + nextCursor
                        + ",\"hasMore\":true,\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        }, 3);

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.RETRY_TRANSIENT, res.outcome);
        assertEquals(3, pullCalls.get());
        assertEquals(List.of(0L, 10L, 20L), requestedCursors);
        assertEquals(30L, database.syncDao().findState(SyncEngine.scopeFor(USER_ID)).cursor);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonPositiveMaxPullPages() {
        engineFor(req -> new HttpResponse(200, "{}"), 0);
    }

    @Test
    public void returnsPermanentFailureAndRollsBackCursorWhenPulledPayloadIsMalformed() throws Exception {
        seedCursor(10L);
        insertTemplate("tpl-keep", "Treino Preservado", SyncStatus.SYNCED, 1L, 1000L);

        SyncEngine engine = engineFor(req -> {
            if (req.url.contains("/api/v1/sync/pull")) {
                JSONObject badRecord = new JSONObject()
                        .put("type", "workout_template")
                        .put("id", "tpl-corrupt")
                        .put("serverVersion", 2L)
                        .put("updatedAt", "2026-09-21T12:05:00Z")
                        .put("deleted", false)
                        .put("payload", new JSONObject()
                                .put("name", "Quebrado")
                                .put("origin", "UNKNOWN_ORIGIN"));
                JSONObject response = new JSONObject()
                        .put("changes", new JSONArray().put(badRecord))
                        .put("nextCursor", 25L)
                        .put("hasMore", false)
                        .put("resyncRequired", false)
                        .put("fullSnapshot", false);
                return new HttpResponse(200, response.toString());
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        SyncEngine.SyncResult res = engine.syncNow();
        assertEquals(SyncEngine.Outcome.FAILED_PERMANENT, res.outcome);
        assertEquals(10L, database.syncDao().findState(SyncEngine.scopeFor(USER_ID)).cursor);
        assertNotNull(database.syncDao().findTemplateAny("tpl-keep", USER_ID));
        assertNull(database.syncDao().findTemplateAny("tpl-corrupt", USER_ID));
    }

    @FunctionalInterface
    private interface JsonTransport {
        HttpResponse handle(HttpTransport.HttpRequest req) throws java.io.IOException, org.json.JSONException;
    }

    private SyncEngine engineFor(JsonTransport handler) {
        return engineFor(handler, SyncEngine.DEFAULT_MAX_PULL_PAGES);
    }

    private SyncEngine engineFor(JsonTransport handler, int maxPullPages) {
        HttpTransport transport = req -> {
            try {
                return handler.handle(req);
            } catch (org.json.JSONException e) {
                throw new java.io.IOException(e);
            }
        };
        return new SyncEngine(database, tokenStore, new FlowGymApiClient(transport),
                catalogSeeder, clock, IdGenerator.UUID_V7, maxPullPages);
    }

    private void seedCursor(long cursor) {
        SyncStateEntity state = new SyncStateEntity();
        state.scope = SyncEngine.scopeFor(USER_ID);
        state.cursor = cursor;
        state.updatedAt = 1000L;
        database.syncDao().upsertState(state);
    }

    private static long extractCursor(String url) {
        int idx = url.indexOf("cursor=");
        assertTrue("Expected cursor query param in " + url, idx >= 0);
        String tail = url.substring(idx + "cursor=".length());
        int amp = tail.indexOf('&');
        return Long.parseLong(amp >= 0 ? tail.substring(0, amp) : tail);
    }

    private WorkoutTemplateEntity insertTemplate(String id, String name, SyncStatus syncStatus,
                                                 Long serverVersion, long updatedAt) {
        WorkoutTemplateEntity tpl = new WorkoutTemplateEntity();
        tpl.id = id;
        tpl.ownerUserId = USER_ID;
        tpl.name = name;
        tpl.origin = TemplateOrigin.CREATED;
        tpl.createdAt = updatedAt;
        tpl.updatedAt = updatedAt;
        tpl.syncStatus = syncStatus;
        tpl.serverVersion = serverVersion;
        database.syncDao().insertTemplate(tpl);
        return tpl;
    }

    private WorkoutSessionEntity insertSession(String id, SessionStatus status,
                                               SyncStatus syncStatus, long updatedAt) {
        WorkoutSessionEntity s = new WorkoutSessionEntity();
        s.id = id;
        s.ownerUserId = USER_ID;
        s.name = "Treino";
        s.status = status;
        s.startedAt = updatedAt;
        s.endedAt = status == SessionStatus.ACTIVE ? null : updatedAt + 1000L;
        s.timeZone = "UTC";
        s.localDate = "2026-09-21";
        s.createdAt = updatedAt;
        s.updatedAt = updatedAt;
        s.syncStatus = syncStatus;
        database.syncDao().insertSession(s);
        return s;
    }

    private static String readAsset(Context context, String path) throws Exception {
        try (InputStream in = context.getAssets().open(path);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
