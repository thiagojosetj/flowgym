package io.github.thiagojosetj.gym.ui.sharing;

import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.remote.ShareJsonCodec;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.SharedExerciseSpec;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSlotSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedRoutineSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedSetSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateExerciseSnapshot;
import io.github.thiagojosetj.gym.domain.sharing.SharedTemplateSnapshot;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.domain.template.TemplateSummary;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.ui.MainActivity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.ViewMatchers.Visibility;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ShareFlowTest {

    @Test
    public void publishTemplateWithDefaultsOffCopyCodeQrAndRevokeAndHideOnArchived() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        String tplId = createLocalTemplate(container, userId, "Push A");
        signIn(container, userId);

        AtomicReference<JSONObject> publishedBody = new AtomicReference<>();
        AtomicBoolean revoked = new AtomicBoolean(false);
        app.setHttpTransport(req -> {
            try {
                if ("GET".equals(req.method) && req.url.contains("/api/v1/shares")) {
                    return new HttpResponse(200, "[]");
                }
                if ("POST".equals(req.method) && req.url.endsWith("/api/v1/shares")) {
                    publishedBody.set(new JSONObject(req.jsonBody));
                    return new HttpResponse(201, shareSummaryJson("sh-1", tplId, "Push A", "ABCD2345"));
                }
                if ("DELETE".equals(req.method) && req.url.endsWith("/api/v1/shares/sh-1")) {
                    revoked.set(true);
                    return new HttpResponse(204, "");
                }
                throw new AssertionError("Unexpected request: " + req.method + " " + req.url);
            } catch (Exception e) {
                throw new IOException(e);
            }
        });

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withContentDescription(app.getString(R.string.template_more_options, "Push A")))
                    .perform(click());
            onView(withText(R.string.share_action)).perform(click());

            // PRODUCT_SPEC §14 & Q4: weights and notes switches must start unchecked
            onView(withId(R.id.switch_include_weights)).inRoot(isDialog()).check(matches(not(isChecked())));
            onView(withId(R.id.switch_include_notes)).inRoot(isDialog()).check(matches(not(isChecked())));
            onView(withId(R.id.share_privacy_notice)).inRoot(isDialog()).check(matches(isDisplayed()));

            onView(withId(R.id.button_generate_share)).inRoot(isDialog()).perform(scrollTo(), click());

            assertNotNull(publishedBody.get());
            assertFalse(publishedBody.get().getBoolean("includePlannedWeights"));
            assertFalse(publishedBody.get().getBoolean("includeNotes"));

            onView(withId(R.id.share_active_container)).inRoot(isDialog())
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.share_code_text)).inRoot(isDialog()).check(matches(withText("ABCD-2345")));
            onView(withId(R.id.share_url_text)).inRoot(isDialog())
                    .check(matches(withText("https://flowgym.app/s/ABCD2345")));
            onView(withId(R.id.share_qr_view)).inRoot(isDialog())
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));

            onView(withId(R.id.button_copy_code)).inRoot(isDialog()).perform(scrollTo(), click());
            ClipboardManager cm = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
            assertEquals("ABCD-2345", cm.getPrimaryClip().getItemAt(0).getText().toString());

            onView(withId(R.id.button_revoke_share)).inRoot(isDialog()).perform(scrollTo(), click());
            onView(withText(R.string.share_revoke_confirm_title)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.share_revoke_button)).inRoot(isDialog()).perform(click());

            assertTrue(revoked.get());
            onView(withId(R.id.share_active_container)).inRoot(isDialog())
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.share_status_message)).inRoot(isDialog())
                    .check(matches(withText(R.string.share_revoked_feedback)));
        }

        // Archived templates must not offer Share
        container.templates.setArchived(tplId, true, () -> {}, err -> {});
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.action_toggle_archived)).perform(click());
            onView(withContentDescription(app.getString(R.string.template_more_options, "Push A")))
                    .perform(click());
            onView(withText(R.string.share_action)).check(doesNotExist());
        }
    }

    @Test
    public void deepLinkOpensPreviewAndImportsIndependentTemplateCopy() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();

        SharedTemplateSnapshot remoteTemplate = remoteTemplateSnapshot("remote-tpl-99", "Push Compartilhado");
        String resolvedJson = resolvedTemplateJson("ABCD2345", remoteTemplate);
        app.setHttpTransport(req -> {
            if (req.url.endsWith("/api/v1/shares/ABCD2345")) {
                return new HttpResponse(200, resolvedJson);
            }
            throw new IOException("Unexpected: " + req.url);
        });

        Intent deepLinkIntent = new Intent(
                Intent.ACTION_VIEW,
                Uri.parse("flowgym://share/ABCD2345"),
                app,
                MainActivity.class);

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(deepLinkIntent)) {
            onView(withId(R.id.preview_card)).check(matches(isDisplayed()));
            onView(withId(R.id.preview_title)).check(matches(withText("Push Compartilhado")));
            onView(withId(R.id.preview_weights_status))
                    .check(matches(withText(R.string.share_import_weights_omitted)));
            onView(withId(R.id.preview_custom_exercises_notice))
                    .check(matches(withText(containsString("Crucifixo autoral"))));

            onView(withId(R.id.button_confirm_import)).perform(scrollTo(), click());
        }

        List<TemplateSummary> active = LiveDataTestUtil.getOrAwaitValue(container.templates.observeTemplates());
        assertEquals(1, active.size());
        assertEquals("Push Compartilhado", active.get(0).name());
        WorkoutTemplateEntity saved = container.database.templateDao().findById(active.get(0).id());
        assertNotNull(saved);
        assertEquals(TemplateOrigin.IMPORTED, saved.origin);
        assertEquals("remote-tpl-99", saved.originTemplateId);
        assertEquals(SyncStatus.PENDING, saved.syncStatus);
    }

    @Test
    public void manualLookupHandlesRevokedExpiredNotFoundOfflineAndImportsRoutine() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        String tplId = createLocalTemplate(container, userId, "Upper Local");
        insertLocalRoutine(container, userId, "Rotina Local", tplId);

        SharedRoutineSnapshot remoteRoutine = new SharedRoutineSnapshot(
                "remote-r-1",
                "Rotina Importada",
                RoutineKind.CYCLE,
                java.util.Arrays.asList(
                        new SharedRoutineSlotSnapshot(0, 0, "Dia A"),
                        new SharedRoutineSlotSnapshot(1, null, "Descanso")),
                Collections.singletonList(remoteTemplateSnapshot("remote-t-1", "Upper Importado")));
        String routineJson = resolvedRoutineJson("WXYZ2345", remoteRoutine);

        AtomicBoolean offline = new AtomicBoolean(false);
        app.setHttpTransport(req -> {
            if (offline.get()) {
                throw new IOException("No network");
            }
            if (req.url.endsWith("/api/v1/shares/REV23456")) {
                return new HttpResponse(410, "{\"code\":\"SHARE_REVOKED\",\"detail\":\"Revoked\"}");
            }
            if (req.url.endsWith("/api/v1/shares/EXP23456")) {
                return new HttpResponse(410, "{\"code\":\"SHARE_EXPIRED\",\"detail\":\"Expired\"}");
            }
            if (req.url.endsWith("/api/v1/shares/M2345678")) {
                return new HttpResponse(404, "{\"code\":\"SHARE_NOT_FOUND\",\"detail\":\"Missing\"}");
            }
            if (req.url.endsWith("/api/v1/shares/WXYZ2345")) {
                return new HttpResponse(200, routineJson);
            }
            throw new AssertionError("Unexpected URL: " + req.url);
        });

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.button_manage_routines)).perform(click());
            // Routine card offers Share button
            onView(withId(R.id.button_share)).perform(click());
            onView(withId(R.id.share_title)).inRoot(isDialog())
                    .check(matches(withText(containsString("Rotina Local"))));
            onView(androidx.test.espresso.matcher.ViewMatchers.isRoot()).inRoot(isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.pressBack());

            // Open Import from RoutineListFragment toolbar
            onView(withId(R.id.action_import_share)).perform(click());

            onView(withId(R.id.input_code)).perform(replaceText("REV23456"), closeSoftKeyboard());
            onView(withId(R.id.button_lookup)).perform(click());
            onView(withId(R.id.import_error_text))
                    .check(matches(withText(R.string.share_import_error_revoked)));
            onView(withId(R.id.preview_card))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withId(R.id.input_code)).perform(replaceText("EXP23456"), closeSoftKeyboard());
            onView(withId(R.id.button_lookup)).perform(click());
            onView(withId(R.id.import_error_text))
                    .check(matches(withText(R.string.share_import_error_expired)));

            onView(withId(R.id.input_code)).perform(replaceText("M2345678"), closeSoftKeyboard());
            onView(withId(R.id.button_lookup)).perform(click());
            onView(withId(R.id.import_error_text))
                    .check(matches(withText(R.string.share_import_error_not_found)));

            offline.set(true);
            onView(withId(R.id.input_code)).perform(replaceText("WXYZ2345"), closeSoftKeyboard());
            onView(withId(R.id.button_lookup)).perform(click());
            onView(withId(R.id.import_error_text))
                    .check(matches(withText(R.string.share_error_offline)));

            offline.set(false);
            onView(withId(R.id.input_code)).perform(replaceText("https://flowgym.app/s/wxyz-2345"),
                    closeSoftKeyboard());
            onView(withId(R.id.button_lookup)).perform(click());
            onView(withId(R.id.preview_card)).check(matches(isDisplayed()));
            onView(withId(R.id.preview_title)).check(matches(withText("Rotina Importada")));
            onView(withId(R.id.button_confirm_import)).perform(scrollTo(), click());
        }

        List<RoutineEntity> routines = container.database.routineDao().findRoutines();
        assertEquals(2, routines.size());
        RoutineEntity imported = routines.stream()
                .filter(r -> "Rotina Importada".equals(r.name))
                .findFirst()
                .orElseThrow();
        assertFalse(imported.isActive);
        assertEquals(SyncStatus.PENDING, imported.syncStatus);
    }

    private static void signIn(AppContainer container, String userId) {
        container.tokenStore.save(new AuthSession(
                userId,
                "athlete@flowgym.app",
                "Thiago",
                "acc-1",
                "ref-1",
                container.clock.millis() + 120_000L,
                "Pixel",
                "https://api.flowgym.app"));
    }

    private static String createLocalTemplate(AppContainer container, String userId, String name) {
        String tplId = IdGenerator.UUID_V7.newId();
        String exId = container.database.exerciseDao().findSystemExercisesWithCode().get(0).id;
        WorkoutTemplateEntity root = new WorkoutTemplateEntity();
        root.id = tplId;
        root.ownerUserId = userId;
        root.name = name;
        root.notes = "Nota privada";
        root.origin = TemplateOrigin.CREATED;
        root.createdAt = container.clock.millis();
        root.updatedAt = container.clock.millis();
        root.syncStatus = SyncStatus.PENDING;

        TemplateExerciseEntity te = new TemplateExerciseEntity();
        te.id = IdGenerator.UUID_V7.newId();
        te.templateId = tplId;
        te.exerciseId = exId;
        te.position = 0;
        te.restSeconds = 90;
        te.notes = "Nota exercício";
        te.sideMode = SideMode.COMBINED;

        TemplateSetEntity set = new TemplateSetEntity();
        set.id = IdGenerator.UUID_V7.newId();
        set.templateExerciseId = te.id;
        set.position = 0;
        set.targetRepsMin = 8;
        set.targetRepsMax = 8;
        set.targetWeightGrams = 80_000L;

        container.database.templateDao().saveAggregate(
                root, true, Collections.singletonList(te), Collections.singletonList(set));
        return tplId;
    }

    private static void insertLocalRoutine(AppContainer container, String userId, String name, String tplId) {
        RoutineEntity r = new RoutineEntity();
        r.id = IdGenerator.UUID_V7.newId();
        r.ownerUserId = userId;
        r.name = name;
        r.kind = RoutineKind.CYCLE;
        r.anchorDate = "2026-09-21";
        r.isActive = false;
        r.createdAt = container.clock.millis();
        r.updatedAt = container.clock.millis();
        r.syncStatus = SyncStatus.PENDING;
        container.database.routineDao().insertRoutine(r);

        RoutineSlotEntity s = new RoutineSlotEntity();
        s.id = IdGenerator.UUID_V7.newId();
        s.routineId = r.id;
        s.dayIndex = 0;
        s.templateId = tplId;
        container.database.routineDao().insertSlots(Collections.singletonList(s));
    }

    private static SharedTemplateSnapshot remoteTemplateSnapshot(String sourceId, String name) {
        SharedExerciseSpec spec = new SharedExerciseSpec(
                null,
                "Crucifixo autoral",
                TrackingType.WEIGHT_REPS,
                LoadBasis.PER_IMPLEMENT,
                2,
                Laterality.BILATERAL,
                Collections.singletonList("chest.middle"),
                Collections.emptyList(),
                Collections.singletonList("dumbbell"),
                null, null, null, null);
        return new SharedTemplateSnapshot(
                sourceId,
                name,
                "Descrição",
                null,
                Collections.emptyList(),
                Collections.singletonList(new SharedTemplateExerciseSnapshot(
                        0, null, 90, null, SideMode.COMBINED, null, spec,
                        Collections.singletonList(new SharedSetSnapshot(0, 10, 10, null, null, 90, null)))));
    }

    private static String shareSummaryJson(String id, String sourceId, String title, String code) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("kind", ShareKind.WORKOUT_TEMPLATE.name());
        obj.put("sourceId", sourceId);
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
        return obj.toString();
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
}
