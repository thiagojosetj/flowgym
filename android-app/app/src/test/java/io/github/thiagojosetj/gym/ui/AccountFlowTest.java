package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.sync.ConflictStrategy;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class AccountFlowTest {

    private static final String REMOTE_USER_ID = "019a0000-0000-7000-8000-000000000001";

    @Test
    public void registerAccountMigratesLocalTemplatesAndSyncsWithoutBlockingOfflineWork() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String localUserId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        String templateId = createTemplate(container, "Treino Offline");

        AtomicReference<JSONArray> pushed = new AtomicReference<>();
        setJsonTransport(app, req -> {
            if (req.url.endsWith("/api/v1/auth/register")) {
                return new HttpResponse(201, "{\"tokenType\":\"Bearer\",\"accessToken\":\"acc-1\","
                        + "\"refreshToken\":\"ref-1\",\"expiresInSeconds\":900,"
                        + "\"user\":{\"id\":\"" + REMOTE_USER_ID + "\",\"email\":\"thiago@flowgym.app\","
                        + "\"displayName\":\"Thiago\"}}");
            }
            if (req.url.contains("/api/v1/sync/push")) {
                JSONArray changes = new JSONObject(req.jsonBody).getJSONArray("changes");
                pushed.set(changes);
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
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openSettings();
            onView(withId(R.id.account_status)).perform(scrollTo())
                    .check(matches(withText(R.string.settings_account_offline)));

            onView(withId(R.id.btn_account_register)).perform(scrollTo(), click());
            onView(withId(R.id.auth_email_input)).inRoot(isDialog())
                    .perform(replaceText("thiago@flowgym.app"), closeSoftKeyboard());
            onView(withId(R.id.auth_password_input)).inRoot(isDialog())
                    .perform(replaceText("StrongPass123"), closeSoftKeyboard());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.account_status)).perform(scrollTo())
                    .check(matches(withText(containsString("thiago@flowgym.app"))));
            onView(withId(R.id.btn_account_logout)).perform(scrollTo())
                    .check(matches(isDisplayed()));
        }

        assertEquals(REMOTE_USER_ID,
                container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID));
        assertNotEquals(localUserId, REMOTE_USER_ID);
        assertNotNull("Local template must be reassigned to remote user",
                container.database.syncDao().findTemplateAny(templateId, REMOTE_USER_ID));
        assertNotNull("Local template must be pushed upon registration", pushed.get());
    }

    @Test
    public void loginPromptsMergeChoiceAndLogoutRestoresSeparateLocalProfileWhenWipingAccount() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String localUserId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        String localTemplateId = createTemplate(container, "Local Apenas");

        setJsonTransport(app, req -> {
            if (req.url.endsWith("/api/v1/auth/login")) {
                return new HttpResponse(200, "{\"tokenType\":\"Bearer\",\"accessToken\":\"acc-2\","
                        + "\"refreshToken\":\"ref-2\",\"expiresInSeconds\":900,"
                        + "\"user\":{\"id\":\"" + REMOTE_USER_ID + "\",\"email\":\"conta@flowgym.app\","
                        + "\"displayName\":\"Conta\"}}");
            }
            if (req.url.endsWith("/api/v1/auth/logout")) {
                return new HttpResponse(204, "");
            }
            if (req.url.contains("/api/v1/sync/push")) {
                return new HttpResponse(200, "{\"results\":[]}");
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                JSONObject tplPayload = new JSONObject()
                        .put("id", "remote-tpl-1")
                        .put("name", "Treino Nuvem")
                        .put("sortOrder", 0)
                        .put("origin", "CREATED")
                        .put("createdAt", 1000L)
                        .put("updatedAt", 1000L)
                        .put("groups", new JSONArray())
                        .put("exercises", new JSONArray())
                        .put("sets", new JSONArray());
                JSONObject rec = new JSONObject()
                        .put("type", "workout_template")
                        .put("id", "remote-tpl-1")
                        .put("serverVersion", 1L)
                        .put("updatedAt", "2026-09-21T12:00:00Z")
                        .put("deleted", false)
                        .put("payload", tplPayload);
                return new HttpResponse(200, new JSONObject()
                        .put("changes", new JSONArray().put(rec))
                        .put("nextCursor", 2L)
                        .put("hasMore", false)
                        .put("resyncRequired", false)
                        .put("fullSnapshot", true)
                        .toString());
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openSettings();
            onView(withId(R.id.btn_account_login)).perform(scrollTo(), click());
            onView(withId(R.id.auth_email_input)).inRoot(isDialog())
                    .perform(replaceText("conta@flowgym.app"), closeSoftKeyboard());
            onView(withId(R.id.auth_password_input)).inRoot(isDialog())
                    .perform(replaceText("StrongPass123"), closeSoftKeyboard());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());

            // Explicit merge choice dialog appears because local data exists.
            onView(withText(R.string.account_dialog_merge_title)).inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(R.string.account_dialog_merge_separate)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.account_status)).perform(scrollTo())
                    .check(matches(withText(containsString("conta@flowgym.app"))));
            assertNotNull(container.database.syncDao().findTemplateAny("remote-tpl-1", REMOTE_USER_ID));
            assertNotNull("Separate local template stays under local user",
                    container.database.syncDao().findTemplateAny(localTemplateId, localUserId));

            // Logout wiping remote data from device restores the separate local profile.
            // Scroll below btn_account_logout first so any login Snackbar does not overlap it.
            onView(withId(R.id.version)).perform(scrollTo());
            onView(withId(R.id.btn_account_logout)).perform(scrollTo(), click());
            onView(withText(R.string.account_dialog_logout_wipe)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.account_status)).perform(scrollTo())
                    .check(matches(withText(R.string.settings_account_offline)));
        }

        assertNull(container.tokenStore.load());
        assertNull("Remote account template must be wiped from device",
                container.database.syncDao().findTemplateAny("remote-tpl-1", REMOTE_USER_ID));
        assertEquals(localUserId,
                container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID));
        assertNotNull(container.database.syncDao().findTemplateAny(localTemplateId, localUserId));
    }

    @Test
    public void displaysAndResolvesSyncConflictsAndSupportsLogoutKeepingLocalCopy() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();

        setJsonTransport(app, req -> {
            if (req.url.endsWith("/api/v1/auth/google")) {
                return new HttpResponse(200, "{\"tokenType\":\"Bearer\",\"accessToken\":\"acc-g\","
                        + "\"refreshToken\":\"ref-g\",\"expiresInSeconds\":900,"
                        + "\"user\":{\"id\":\"" + REMOTE_USER_ID + "\",\"email\":\"google@flowgym.app\","
                        + "\"displayName\":\"Google\"}}");
            }
            if (req.url.endsWith("/api/v1/auth/logout")) {
                throw new java.io.IOException("Offline during logout");
            }
            if (req.url.contains("/api/v1/sync/push")) {
                return new HttpResponse(200, "{\"results\":[]}");
            }
            if (req.url.contains("/api/v1/sync/pull")) {
                return new HttpResponse(200, "{\"changes\":[],\"nextCursor\":1,\"hasMore\":false,"
                        + "\"resyncRequired\":false,\"fullSnapshot\":false}");
            }
            return new HttpResponse(200, "{\"version\":3,\"upToDate\":true,\"checksum\":\"x\",\"catalog\":null}");
        });

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openSettings();
            onView(withId(R.id.btn_account_google)).perform(scrollTo(), click());
            onView(withId(R.id.auth_google_token_input)).inRoot(isDialog())
                    .perform(replaceText("valid-google-id-token"), closeSoftKeyboard());
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());

            // Inject an unresolved conflict for the signed-in account.
            SyncConflictEntity conflict = new SyncConflictEntity();
            conflict.id = "conflict-ui-1";
            conflict.ownerUserId = REMOTE_USER_ID;
            conflict.entityType = "workout_template";
            conflict.entityId = "tpl-x";
            conflict.strategy = ConflictStrategy.CONFLICT_COPY.name();
            conflict.summary = "Cópia de conflito criada: Push A (conflito)";
            conflict.createdAt = 1000L;
            container.database.syncDao().insertConflict(conflict);

            onView(withId(R.id.btn_account_conflicts)).perform(scrollTo())
                    .check(matches(isDisplayed()))
                    .perform(click());
            onView(withText(containsString("Cópia de conflito criada"))).inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(R.string.account_dialog_conflict_resolve)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.btn_account_conflicts)).check(matches(not(isDisplayed())));

            // Logout offline keeping local copy must succeed cleanly and preserve data locally.
            onView(withId(R.id.version)).perform(scrollTo());
            onView(withId(R.id.btn_account_logout)).perform(scrollTo(), click());
            onView(withText(R.string.account_dialog_logout_keep)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.account_status)).perform(scrollTo())
                    .check(matches(withText(R.string.settings_account_offline)));
        }
        assertNull(container.tokenStore.load());
    }

    @FunctionalInterface
    private interface JsonTransport {
        HttpResponse handle(io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpRequest req)
                throws java.io.IOException, org.json.JSONException;
    }

    private static void setJsonTransport(TestGymApplication app, JsonTransport handler) {
        app.setHttpTransport(req -> {
            try {
                return handler.handle(req);
            } catch (org.json.JSONException e) {
                throw new java.io.IOException(e);
            }
        });
    }

    private static void openSettings() {
        onView(withContentDescription(R.string.action_settings)).perform(click());
    }

    private static String createTemplate(AppContainer container, String name) throws Exception {
        String exerciseId = null;
        for (ExerciseSummary summary : LiveDataTestUtil.getOrAwaitValue(
                container.exercises.observeLibrary(ExerciseFilter.none()))) {
            if ("Supino reto com barra".equals(summary.name())) {
                exerciseId = summary.id();
                break;
            }
        }
        assertNotNull(exerciseId);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        container.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, err -> {
            throw new AssertionError(err);
        });
        TemplateDraft draft = TemplateDraft.newTemplate(container.ids);
        draft.rename(name);
        draft.addExercises(refs.get(), new TemplateDefaults(1, RepRange.exactly(10), 40, 90));
        AtomicReference<String> id = new AtomicReference<>();
        container.templates.save(draft, id::set, err -> {
            throw new AssertionError(err);
        });
        return id.get();
    }
}
