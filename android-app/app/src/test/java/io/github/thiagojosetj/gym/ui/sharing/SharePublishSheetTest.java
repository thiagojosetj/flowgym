package io.github.thiagojosetj.gym.ui.sharing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.repository.ShareRepository;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.ui.MainActivity;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SharePublishSheetTest {

    private static ShareRepository testRepoOverride;

    @After
    public void tearDown() {
        testRepoOverride = null;
    }

    @Test
    public void ignoresStaleInitialLookupAfterPublishAndBlocksDoublePublish() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        String templateId = createTemplate(container, "Push A");
        signIn(container, userId);

        List<Runnable> queue = new ArrayList<>();
        AtomicInteger postCount = new AtomicInteger(0);
        FlowGymApiClient apiClient = new FlowGymApiClient(req -> {
            if ("GET".equals(req.method) && req.url.contains("/api/v1/shares")) {
                return new HttpResponse(200, "[" + shareJson("old-id", templateId, "Push A", "AAAA2345") + "]");
            }
            if ("POST".equals(req.method) && req.url.endsWith("/api/v1/shares")) {
                postCount.incrementAndGet();
                return new HttpResponse(201, shareJson("new-id", templateId, "Push A", "BBBB2345"));
            }
            throw new IOException("Unexpected request: " + req.method + " " + req.url);
        });
        testRepoOverride = new ShareRepository(
                container.database, container.users, container.tokenStore, apiClient,
                container.syncScheduler, new AppExecutors(queue::add, Runnable::run),
                TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC, container.ids);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<TestableSharePublishSheet> sheetRef = new AtomicReference<>();
            scenario.onActivity(activity -> {
                Fragment host = currentHostFragment(activity);
                TestableSharePublishSheet sheet = new TestableSharePublishSheet();
                sheet.setArguments(SharePublishSheet.forTemplate(templateId, "Push A").getArguments());
                sheet.showNow(host.getChildFragmentManager(), "share_test");
                sheetRef.set(sheet);
            });

            // Initial listActiveShares is queued at index 0.
            assertEquals(1, queue.size());

            TestableSharePublishSheet sheet = sheetRef.get();
            assertNotNull(sheet);
            Dialog dialog = sheet.requireDialog();
            View generateBtn = dialog.findViewById(R.id.button_generate_share);
            TextView codeText = dialog.findViewById(R.id.share_code_text);
            View activeContainer = dialog.findViewById(R.id.share_active_container);

            // Trigger publish twice concurrently -> only 1 POST queued (index 1).
            generateBtn.performClick();
            generateBtn.performClick();
            assertEquals(2, queue.size());

            // Complete publish (index 1) first -> displays BBBB-2345.
            queue.get(1).run();
            assertEquals(1, postCount.get());
            assertEquals(View.VISIBLE, activeContainer.getVisibility());
            assertEquals("BBBB-2345", codeText.getText().toString());

            // Now stale initial lookup (index 0, returning AAAA-2345) finishes late -> must be ignored.
            queue.get(0).run();
            assertEquals(View.VISIBLE, activeContainer.getVisibility());
            assertEquals("BBBB-2345", codeText.getText().toString());
            assertTrue(generateBtn.isEnabled());
        }
    }

    public static class TestableSharePublishSheet extends SharePublishSheet {
        @Override
        ShareRepository shareRepository() {
            return testRepoOverride;
        }
    }

    private static Fragment currentHostFragment(MainActivity activity) {
        NavHostFragment navHost = (NavHostFragment) activity.getSupportFragmentManager()
                .findFragmentById(R.id.nav_host);
        assertNotNull(navHost);
        Fragment current = navHost.getChildFragmentManager().getPrimaryNavigationFragment();
        assertNotNull(current);
        return current;
    }

    private static String createTemplate(AppContainer container, String name) throws Exception {
        String exerciseId = null;
        for (ExerciseSummary summary
                : LiveDataTestUtil.getOrAwaitValue(container.exercises.observeLibrary(ExerciseFilter.none()))) {
            if ("Supino reto com barra".equals(summary.name())) {
                exerciseId = summary.id();
                break;
            }
        }
        assertNotNull(exerciseId);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        container.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, error -> {
            throw new AssertionError(error);
        });
        TemplateDraft draft = TemplateDraft.newTemplate(container.ids);
        draft.rename(name);
        draft.addExercises(refs.get(), new TemplateDefaults(2, RepRange.exactly(10), 40, 60));
        AtomicReference<String> idRef = new AtomicReference<>();
        container.templates.save(draft, idRef::set, error -> {
            throw new AssertionError(error);
        });
        return idRef.get();
    }

    private static void signIn(AppContainer container, String userId) {
        container.tokenStore.save(new AuthSession(
                userId, "athlete@flowgym.example", "Thiago",
                "acc-token", "ref-token",
                TestContainers.FIXED_CLOCK.millis() + 3_600_000L,
                "Pixel", "https://api.flowgym.example"));
    }

    private static String shareJson(String id, String sourceId, String title, String code) {
        return "{\"id\":\"" + id + "\","
                + "\"kind\":\"WORKOUT_TEMPLATE\","
                + "\"sourceId\":\"" + sourceId + "\","
                + "\"title\":\"" + title + "\","
                + "\"code\":\"" + code + "\","
                + "\"token\":\"tok-" + id + "\","
                + "\"shareUrl\":\"https://flowgym.example/s/" + code + "\","
                + "\"deepLinkUrl\":\"flowgym://share/" + code + "\","
                + "\"includePlannedWeights\":false,"
                + "\"includeNotes\":false,"
                + "\"createdAt\":\"2026-09-21T12:00:00Z\","
                + "\"expiresAt\":null,"
                + "\"revokedAt\":null}";
    }
}
