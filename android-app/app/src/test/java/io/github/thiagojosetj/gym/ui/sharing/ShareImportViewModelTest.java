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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.HttpTransport;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.remote.ShareJsonCodec;
import io.github.thiagojosetj.gym.data.repository.ShareRepository;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ImportResult;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.SharedExerciseSpec;
import io.github.thiagojosetj.gym.domain.sharing.SharedSetSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateExerciseSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ShareImportViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private AtomicReference<HttpTransport> transportRef;
    private ShareImportViewModel viewModel;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();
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
        viewModel = new ShareImportViewModel(queuedRepo);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void ignoresStaleLookupResultAndErrorWhenNewerLookupStarted() {
        transportRef.set(req -> {
            try {
                if (req.url.endsWith("/api/v1/shares/AAAA2345")) {
                    return new HttpResponse(200, resolvedTemplateJson("AAAA2345", templateSnapshot("Treino Antigo")));
                }
                if (req.url.endsWith("/api/v1/shares/BBBB2345")) {
                    return new HttpResponse(200, resolvedTemplateJson("BBBB2345", templateSnapshot("Treino Novo")));
                }
                if (req.url.endsWith("/api/v1/shares/CCCC2345")) {
                    return new HttpResponse(404, "{\"code\":\"SHARE_NOT_FOUND\",\"detail\":\"Missing\"}");
                }
                if (req.url.endsWith("/api/v1/shares/DDDD2345")) {
                    return new HttpResponse(200, resolvedTemplateJson("DDDD2345", templateSnapshot("Treino Atual")));
                }
                throw new AssertionError("Unexpected request: " + req.method + " " + req.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        viewModel.lookup("AAAA2345");
        viewModel.lookup("BBBB2345");
        assertEquals(2, queue.size());

        // Newer lookup completes first, then older stale lookup arrives late.
        queue.get(1).run();
        ShareImportViewModel.UiState afterFresh = viewModel.state().getValue();
        assertNotNull(afterFresh);
        assertNotNull(afterFresh.resolved);
        assertEquals("Treino Novo", afterFresh.resolved.preview.title());

        queue.get(0).run();
        ShareImportViewModel.UiState afterStaleSuccess = viewModel.state().getValue();
        assertNotNull(afterStaleSuccess);
        assertNotNull(afterStaleSuccess.resolved);
        assertEquals("Treino Novo", afterStaleSuccess.resolved.preview.title());
        assertNull(afterStaleSuccess.error);

        // Stale failure from an older lookup must likewise not overwrite a newer success.
        queue.clear();
        viewModel.lookup("CCCC2345");
        viewModel.lookup("DDDD2345");
        assertEquals(2, queue.size());

        queue.get(1).run();
        queue.get(0).run();

        ShareImportViewModel.UiState afterStaleError = viewModel.state().getValue();
        assertNotNull(afterStaleError);
        assertNotNull(afterStaleError.resolved);
        assertEquals("Treino Atual", afterStaleError.resolved.preview.title());
        assertNull(afterStaleError.error);
    }

    @Test
    public void blocksLookupDuringImportAndPreventsDuplicateImportAfterSuccess() throws Exception {
        transportRef.set(req -> {
            try {
                if (req.url.endsWith("/api/v1/shares/EFGH2345")) {
                    return new HttpResponse(200, resolvedTemplateJson("EFGH2345", templateSnapshot("Push Importado")));
                }
                throw new AssertionError("Unexpected request: " + req.method + " " + req.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        List<Event<ImportResult>> importedEvents = new ArrayList<>();
        viewModel.imported().observeForever(importedEvents::add);

        viewModel.lookup("EFGH2345");
        queue.remove(0).run();
        assertNotNull(viewModel.state().getValue().resolved);

        // First import enqueues disk work; double-tap import and lookup while importing are ignored.
        viewModel.confirmImport();
        assertTrue(viewModel.state().getValue().importing);
        viewModel.confirmImport();
        viewModel.lookup("ZZZZ2345");
        assertEquals(1, queue.size());

        // Finish import -> creates exactly 1 template and ignores a subsequent tap before navigation.
        queue.remove(0).run();
        assertFalse(viewModel.state().getValue().importing);
        assertEquals(1, importedEvents.size());
        assertEquals(1, LiveDataTestUtil.getOrAwaitValue(app.templates.observeTemplates()).size());

        viewModel.confirmImport();
        assertTrue(queue.isEmpty());
        assertEquals(1, importedEvents.size());
        assertEquals(1, LiveDataTestUtil.getOrAwaitValue(app.templates.observeTemplates()).size());
    }

    private static SharedTemplateSnapshot templateSnapshot(String title) {
        SharedExerciseSpec spec = new SharedExerciseSpec(
                null,
                "Supino autoral",
                TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL,
                1,
                Laterality.BILATERAL,
                Collections.singletonList("chest.middle"),
                Collections.emptyList(),
                Collections.singletonList("barbell"),
                null, null, null, null);
        return new SharedTemplateSnapshot(
                "remote-tpl-" + title.hashCode(),
                title,
                null,
                null,
                Collections.emptyList(),
                Collections.singletonList(new SharedTemplateExerciseSnapshot(
                        0, null, 90, null, SideMode.COMBINED, null, spec,
                        Collections.singletonList(new SharedSetSnapshot(0, 8, 8, null, null, 90, null)))));
    }

    private static String resolvedTemplateJson(String code, SharedTemplateSnapshot tpl) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("kind", ShareKind.WORKOUT_TEMPLATE.name());
        obj.put("code", code);
        obj.put("title", tpl.name());
        obj.put("includePlannedWeights", false);
        obj.put("includeNotes", false);
        obj.put("createdAt", "2026-09-21T12:00:00Z");
        obj.put("expiresAt", JSONObject.NULL);
        obj.put("template", ShareJsonCodec.encodeTemplate(tpl));
        obj.put("routine", JSONObject.NULL);
        return obj.toString();
    }
}
