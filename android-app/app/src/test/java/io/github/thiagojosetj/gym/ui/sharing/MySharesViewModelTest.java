package io.github.thiagojosetj.gym.ui.sharing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.HttpTransport;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.repository.ShareRepository;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class MySharesViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private AtomicReference<HttpTransport> transportRef;
    private MySharesViewModel viewModel;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();
        String userId = app.users.ensureCurrentUser();
        app.tokenStore.save(new AuthSession(
                userId,
                "athlete@flowgym.app",
                "Thiago",
                "acc-1",
                "ref-1",
                TestContainers.FIXED_CLOCK.millis() + 120_000L,
                "Pixel",
                "https://api.flowgym.app"));

        queue = new ArrayList<>();
        transportRef = new AtomicReference<>(req -> {
            throw new IOException("Offline in unit test");
        });
        ShareRepository queuedRepo = new ShareRepository(
                database,
                app.users,
                app.tokenStore,
                new FlowGymApiClient(req -> transportRef.get().execute(req)),
                app.syncScheduler,
                new AppExecutors(queue::add, Runnable::run),
                TestContainers.FIXED_CLOCK,
                () -> ZoneOffset.UTC,
                app.ids);
        viewModel = new MySharesViewModel(queuedRepo, TestContainers.FIXED_CLOCK);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void ignoresStaleLoadResultAndErrorWhenNewerLoadFinishesFirst() {
        AtomicInteger call = new AtomicInteger(0);
        transportRef.set(req -> {
            try {
                if ("GET".equals(req.method) && req.url.endsWith("/api/v1/shares")) {
                    int n = call.getAndIncrement();
                    if (n == 0) {
                        JSONArray arr = new JSONArray();
                        arr.put(shareJson("sh-fresh", "Push Atual", "AAAA2345"));
                        return new HttpResponse(200, arr.toString());
                    }
                    if (n == 1) {
                        JSONArray arr = new JSONArray();
                        arr.put(shareJson("sh-old", "Push Antigo", "BBBB2345"));
                        return new HttpResponse(200, arr.toString());
                    }
                    if (n == 2) {
                        return new HttpResponse(200, new JSONArray()
                                .put(shareJson("sh-latest", "Push Recente", "CCCC2345"))
                                .toString());
                    }
                    return new HttpResponse(429, "{\"code\":\"RATE_LIMITED\",\"detail\":\"Too many requests\"}");
                }
                throw new AssertionError("Unexpected request: " + req.method + " " + req.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        viewModel.load();
        viewModel.load();
        assertEquals(2, queue.size());

        // Newer load runs first (call 0 -> sh-fresh), then stale load runs late (call 1 -> sh-old).
        queue.get(1).run();
        queue.get(0).run();
        MySharesViewModel.UiState afterStaleSuccess = viewModel.state().getValue();
        assertNotNull(afterStaleSuccess);
        assertEquals(1, afterStaleSuccess.items.size());
        assertEquals("sh-fresh", afterStaleSuccess.items.get(0).record.id);

        // Newer load succeeds (call 2 -> sh-latest), then older failing load arrives late (call 3 -> 429).
        queue.clear();
        viewModel.load();
        viewModel.load();
        assertEquals(2, queue.size());

        queue.get(1).run();
        queue.get(0).run();
        MySharesViewModel.UiState afterStaleError = viewModel.state().getValue();
        assertNotNull(afterStaleError);
        assertEquals(1, afterStaleError.items.size());
        assertEquals("sh-latest", afterStaleError.items.get(0).record.id);
        assertNull(afterStaleError.error);
    }

    @Test
    public void preservesRevokingGuardAcrossConcurrentRefreshAndAllowsRetryAfterFailure() {
        transportRef.set(req -> {
            try {
                if ("GET".equals(req.method) && req.url.endsWith("/api/v1/shares")) {
                    JSONArray arr = new JSONArray();
                    arr.put(shareJson("sh-1", "Push A", "AAAA2345"));
                    arr.put(shareJson("sh-2", "Pull B", "BBBB2345"));
                    return new HttpResponse(200, arr.toString());
                }
                if ("DELETE".equals(req.method) && req.url.endsWith("/api/v1/shares/sh-1")) {
                    throw new IOException("Temporary failure");
                }
                throw new AssertionError("Unexpected request: " + req.method + " " + req.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        viewModel.load();
        queue.remove(0).run();
        assertEquals(2, viewModel.state().getValue().items.size());

        // Start revoking sh-1, then trigger a concurrent list refresh while revoke is still queued.
        viewModel.revoke("sh-1", "Revogado", "Erro ao revogar");
        assertEquals(1, queue.size());
        viewModel.load();
        assertEquals(2, queue.size());
        MySharesViewModel.UiState loadingDuringRevoke = viewModel.state().getValue();
        assertNotNull(loadingDuringRevoke);
        assertTrue(loadingDuringRevoke.loading);
        assertEquals("sh-1", loadingDuringRevoke.revokingId);

        // Complete the concurrent refresh while revoke is still in flight: revoking state stays intact.
        queue.remove(1).run();
        MySharesViewModel.UiState refreshedDuringRevoke = viewModel.state().getValue();
        assertNotNull(refreshedDuringRevoke);
        assertEquals("sh-1", refreshedDuringRevoke.revokingId);
        assertTrue(refreshedDuringRevoke.items.get(0).revoking);
        assertFalse(refreshedDuringRevoke.items.get(1).revoking);

        // Concurrent revoke on sh-2 is ignored while sh-1 revoke is still in flight.
        viewModel.revoke("sh-2", "Revogado", "Erro ao revogar");
        assertEquals(1, queue.size());

        // Finish failing sh-1 revoke -> revokingId clears so user can retry.
        queue.remove(0).run();
        MySharesViewModel.UiState afterError = viewModel.state().getValue();
        assertNotNull(afterError);
        assertNull(afterError.revokingId);

        viewModel.revoke("sh-2", "Revogado", "Erro ao revogar");
        assertEquals(1, queue.size());
    }

    private static JSONObject shareJson(String id, String title, String code) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("kind", ShareKind.WORKOUT_TEMPLATE.name());
        obj.put("sourceId", "src-" + id);
        obj.put("title", title);
        obj.put("code", code);
        obj.put("token", "tok-" + code);
        obj.put("shareUrl", "https://flowgym.app/s/" + code);
        obj.put("deepLinkUrl", "flowgym://share/" + code);
        obj.put("includePlannedWeights", false);
        obj.put("includeNotes", false);
        obj.put("createdAt", "2026-09-21T12:00:00Z");
        obj.put("expiresAt", JSONObject.NULL);
        obj.put("revokedAt", JSONObject.NULL);
        return obj;
    }
}
