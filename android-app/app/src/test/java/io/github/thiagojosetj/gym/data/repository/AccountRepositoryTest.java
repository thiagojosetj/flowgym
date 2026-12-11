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
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.UserProfileEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.remote.HttpTransport;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.repository.AccountRepository.MergeChoice;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.data.sync.SyncEngine;
import io.github.thiagojosetj.gym.data.sync.SyncEngine.SyncResult;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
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

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class AccountRepositoryTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private AppDatabase database;
    private SyncDao syncDao;
    private MutableClock clock;
    private SecureTokenStore tokenStore;
    private AtomicReference<HttpTransport> transportRef;
    private AppContainer container;
    private String localUserId;

    @Before
    public void setUp() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        syncDao = database.syncDao();
        clock = new MutableClock(TestContainers.FIXED_CLOCK.instant());
        tokenStore = new SecureTokenStore(
                new File(temp.getRoot(), "tokens.enc"),
                TestContainers.robolectricTestCipherBox());
        transportRef = new AtomicReference<>(req -> {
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
                req -> transportRef.get().execute(req),
                SyncScheduler.noOpGateway());
        container.start();
        localUserId = container.users.ensureCurrentUser();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void loginMergeLocalDataTransfersRecordsAndPreventsDuplicateActiveRoutineOrGoal() {
        insertTemplate("tpl-local", localUserId, "Treino Local", SyncStatus.SYNCED);
        insertRoutine("r-local", localUserId, "Rotina Local", true);
        insertGoal("g-local", localUserId, true);

        // Pre-seed cloud profile already owning an active routine and an active goal.
        insertCloudProfile("cloud-1");
        insertRoutine("r-cloud", "cloud-1", "Rotina Nuvem", true);
        insertGoal("g-cloud", "cloud-1", true);

        stubAuthAndEmptySync("cloud-1", "a@flowgym.app");

        AtomicReference<SyncResult> resultRef = new AtomicReference<>();
        AtomicReference<Throwable> errRef = new AtomicReference<>();
        container.account.login(
                "https://api.flowgym.test",
                "a@flowgym.app",
                "StrongPass!23",
                MergeChoice.MERGE_LOCAL_DATA,
                resultRef::set,
                errRef::set);

        assertNull(errRef.get());
        assertEquals(SyncEngine.Outcome.SUCCESS, resultRef.get().outcome);
        assertEquals("cloud-1", database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID));
        assertNull(database.metadataDao().get(AppMetadataEntity.KEY_LOCAL_USER_ID));
        assertNull(database.userProfileDao().findById(localUserId));

        WorkoutTemplateEntity mergedTpl = syncDao.findTemplateAny("tpl-local", "cloud-1");
        assertNotNull(mergedTpl);
        assertEquals(SyncStatus.SYNCED, mergedTpl.syncStatus);

        assertTrue("Cloud active routine must stay active",
                syncDao.findRoutineAny("r-cloud", "cloud-1").isActive);
        assertFalse("Merged local routine must be deactivated when target already has an active routine",
                syncDao.findRoutineAny("r-local", "cloud-1").isActive);
        assertTrue("Cloud active goal must stay active",
                syncDao.findGoalAny("g-cloud", "cloud-1").isActive);
        assertFalse("Merged local goal must be deactivated when target already has an active goal",
                syncDao.findGoalAny("g-local", "cloud-1").isActive);
    }

    @Test
    public void loginKeepSeparateProfilePreservesLocalProfileAcrossRemoteSwitchAndRestoresOnLogout() {
        insertTemplate("tpl-local-keep", localUserId, "Meu Local", SyncStatus.PENDING);

        stubAuthAndEmptySync("cloud-1", "c1@flowgym.app");
        container.account.login(
                "https://api.flowgym.test", "c1@flowgym.app", "StrongPass!23",
                MergeChoice.KEEP_SEPARATE_PROFILE, res -> {}, err -> { throw new AssertionError(err); });
        assertEquals("cloud-1", database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID));
        assertEquals(localUserId, database.metadataDao().get(AppMetadataEntity.KEY_LOCAL_USER_ID));
        assertNull(syncDao.findTemplateAny("tpl-local-keep", "cloud-1"));

        // Direct switch into a second cloud account must NOT overwrite KEY_LOCAL_USER_ID with cloud-1.
        stubAuthAndEmptySync("cloud-2", "c2@flowgym.app");
        container.account.login(
                "https://api.flowgym.test", "c2@flowgym.app", "StrongPass!23",
                MergeChoice.KEEP_SEPARATE_PROFILE, res -> {}, err -> { throw new AssertionError(err); });
        assertEquals("cloud-2", database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID));
        assertEquals("Switching cloud accounts must preserve the original offline local profile pointer",
                localUserId, database.metadataDao().get(AppMetadataEntity.KEY_LOCAL_USER_ID));

        insertTemplate("tpl-cloud-2", "cloud-2", "Nuvem 2", SyncStatus.SYNCED);

        // Logout offline without keeping a local copy -> cloud-2 wiped, local profile restored.
        transportRef.set(req -> {
            throw new IOException("Offline");
        });
        AtomicBoolean done = new AtomicBoolean(false);
        container.account.logout(false, () -> done.set(true), err -> { throw new AssertionError(err); });

        assertTrue(done.get());
        assertNull(tokenStore.load());
        assertNull("Logout without keeping copy must wipe remote account data",
                syncDao.findTemplateAny("tpl-cloud-2", "cloud-2"));
        assertEquals(localUserId, database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID));
        assertNull(database.metadataDao().get(AppMetadataEntity.KEY_LOCAL_USER_ID));
        assertNotNull(syncDao.findTemplateAny("tpl-local-keep", localUserId));
    }

    @Test
    public void logoutKeepLocalCopyTransfersCloudDataToFreshOfflineLocalProfileEvenOffline() {
        stubAuthAndEmptySync("cloud-copy", "copy@flowgym.app");
        container.account.login(
                "https://api.flowgym.test", "copy@flowgym.app", "StrongPass!23",
                MergeChoice.MERGE_LOCAL_DATA, res -> {}, err -> { throw new AssertionError(err); });
        insertTemplate("tpl-from-cloud", "cloud-copy", "Do Servidor", SyncStatus.SYNCED);

        transportRef.set(req -> {
            throw new IOException("Offline");
        });
        AtomicBoolean done = new AtomicBoolean(false);
        container.account.logout(true, () -> done.set(true), err -> { throw new AssertionError(err); });

        assertTrue(done.get());
        assertNull(tokenStore.load());
        String newLocalId = database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        assertNotNull(newLocalId);
        assertNotEquals("cloud-copy", newLocalId);
        UserProfileEntity newProfile = database.userProfileDao().findById(newLocalId);
        assertNotNull(newProfile);
        assertTrue(newProfile.isLocal);
        assertNull(database.userProfileDao().findById("cloud-copy"));

        WorkoutTemplateEntity transferred = syncDao.findTemplateAny("tpl-from-cloud", newLocalId);
        assertNotNull(transferred);
        assertEquals(SyncStatus.PENDING, transferred.syncStatus);
    }

    @Test
    public void hasLocalDataAndResolveConflictScopeToCurrentUser() {
        AtomicBoolean initialHasData = new AtomicBoolean(true);
        container.account.hasLocalData(initialHasData::set, err -> { throw new AssertionError(err); });
        assertFalse(initialHasData.get());

        insertTemplate("tpl-owned", localUserId, "Local", SyncStatus.PENDING);
        AtomicBoolean afterHasData = new AtomicBoolean(false);
        container.account.hasLocalData(afterHasData::set, err -> { throw new AssertionError(err); });
        assertTrue(afterHasData.get());

        insertCloudProfile("other-user");
        insertConflict("c-mine", localUserId);
        insertConflict("c-other", "other-user");

        AtomicReference<List<SyncConflictEntity>> mineRef = new AtomicReference<>();
        container.account.loadUnresolvedConflicts(mineRef::set, err -> { throw new AssertionError(err); });
        assertEquals(1, mineRef.get().size());
        assertEquals("c-mine", mineRef.get().get(0).id);

        // Resolving another user's conflict id via current user must leave it unresolved for them.
        container.account.resolveConflict("c-other", () -> {}, err -> { throw new AssertionError(err); });
        assertEquals(1, syncDao.findUnresolvedConflicts("other-user").size());

        container.account.resolveConflict("c-mine", () -> {}, err -> { throw new AssertionError(err); });
        assertEquals(0, syncDao.findUnresolvedConflicts(localUserId).size());
    }

    private void stubAuthAndEmptySync(String userId, String email) {
        transportRef.set(req -> {
            try {
                if (req.url.endsWith("/api/v1/auth/login") || req.url.endsWith("/api/v1/auth/register")) {
                    JSONObject user = new JSONObject()
                            .put("id", userId)
                            .put("email", email)
                            .put("displayName", "Thiago");
                    return new HttpResponse(200, new JSONObject()
                            .put("accessToken", "acc-" + userId)
                            .put("refreshToken", "ref-" + userId)
                            .put("expiresInSeconds", 900)
                            .put("user", user)
                            .toString());
                }
                if (req.url.endsWith("/api/v1/sync/push")) {
                    JSONArray changes = new JSONObject(req.jsonBody).getJSONArray("changes");
                    JSONArray results = new JSONArray();
                    for (int i = 0; i < changes.length(); i++) {
                        JSONObject c = changes.getJSONObject(i);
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
                    return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":1,\"hasMore\":false,"
                            + "\"resyncRequired\":false,\"fullSnapshot\":false}");
                }
                if (req.url.contains("/api/v1/catalog")) {
                    return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
                }
                throw new AssertionError("Unexpected URL: " + req.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });
    }

    private void insertCloudProfile(String id) {
        UserProfileEntity user = new UserProfileEntity();
        user.id = id;
        user.isLocal = false;
        user.remoteUserId = id;
        user.createdAt = 500L;
        user.updatedAt = 500L;
        database.userProfileDao().insert(user);
    }

    private void insertTemplate(String id, String ownerId, String name, SyncStatus syncStatus) {
        WorkoutTemplateEntity tpl = new WorkoutTemplateEntity();
        tpl.id = id;
        tpl.ownerUserId = ownerId;
        tpl.name = name;
        tpl.origin = TemplateOrigin.CREATED;
        tpl.createdAt = 1000L;
        tpl.updatedAt = 1000L;
        tpl.syncStatus = syncStatus;
        syncDao.insertTemplate(tpl);
    }

    private void insertRoutine(String id, String ownerId, String name, boolean active) {
        RoutineEntity r = new RoutineEntity();
        r.id = id;
        r.ownerUserId = ownerId;
        r.name = name;
        r.kind = RoutineKind.CYCLE;
        r.anchorDate = "2026-09-21";
        r.isActive = active;
        r.createdAt = 1000L;
        r.updatedAt = 1000L;
        r.syncStatus = SyncStatus.SYNCED;
        syncDao.insertRoutine(r);
    }

    private void insertGoal(String id, String ownerId, boolean active) {
        GoalEntity g = new GoalEntity();
        g.id = id;
        g.ownerUserId = ownerId;
        g.kind = GoalKind.SESSIONS_PER_WEEK;
        g.target = 3;
        g.startsOn = "2026-09-21";
        g.isActive = active;
        g.createdAt = 1000L;
        g.updatedAt = 1000L;
        g.syncStatus = SyncStatus.SYNCED;
        syncDao.insertGoal(g);
    }

    private void insertConflict(String id, String ownerId) {
        SyncConflictEntity c = new SyncConflictEntity();
        c.id = id;
        c.ownerUserId = ownerId;
        c.entityType = "workout_template";
        c.entityId = "tpl-x";
        c.strategy = "CONFLICT_COPY";
        c.serverVersion = 1L;
        c.summary = "Conflito";
        c.createdAt = 1000L;
        syncDao.insertConflict(c);
    }
}
