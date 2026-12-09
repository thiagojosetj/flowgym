package io.github.thiagojosetj.gym.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.local.dao.SyncDao;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class DataExportFlowTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void exportsJsonBackupViaDocumentPickerWithPrivacyNotice() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        seedCompletedSession(container, userId);

        File jsonFile = tempFolder.newFile("out.json");

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());

            onView(withId(R.id.export_privacy_notice)).perform(scrollTo())
                    .check(matches(isDisplayed()));
            onView(withId(R.id.btn_export_json)).perform(scrollTo(), click());

            scenario.onActivity(activity -> {
                ShadowActivity shadow = Shadows.shadowOf(activity);
                ShadowActivity.IntentForResult started = shadow.getNextStartedActivityForResult();
                assertNotNull(started);
                assertEquals(Intent.ACTION_CREATE_DOCUMENT, started.intent.getAction());
                assertEquals("application/json", started.intent.getType());
                assertEquals("flowgym-backup-2026-09-21.json",
                        started.intent.getStringExtra(Intent.EXTRA_TITLE));
                shadow.receiveResult(
                        started.intent,
                        Activity.RESULT_OK,
                        new Intent().setData(Uri.fromFile(jsonFile)));
            });

            onView(withText(containsString("Backup JSON salvo"))).check(matches(isDisplayed()));
            String writtenJson = Files.readString(jsonFile.toPath(), StandardCharsets.UTF_8);
            JSONObject parsed = new JSONObject(writtenJson);
            assertEquals(1, parsed.getInt("schemaVersion"));
            assertEquals(1, parsed.getJSONArray("completedSessions").length());
            assertEquals("Push Dia A",
                    parsed.getJSONArray("completedSessions").getJSONObject(0).getString("name"));
        }
    }

    @Test
    public void exportsCsvHistoryViaDocumentPicker() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        seedCompletedSession(container, userId);

        File csvFile = tempFolder.newFile("out.csv");

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());

            onView(withId(R.id.btn_export_csv)).perform(scrollTo(), click());
            scenario.onActivity(activity -> {
                ShadowActivity shadow = Shadows.shadowOf(activity);
                ShadowActivity.IntentForResult started = shadow.getNextStartedActivityForResult();
                assertNotNull(started);
                assertEquals(Intent.ACTION_CREATE_DOCUMENT, started.intent.getAction());
                assertEquals("text/csv", started.intent.getType());
                assertEquals("flowgym-historico-2026-09-21.csv",
                        started.intent.getStringExtra(Intent.EXTRA_TITLE));
                shadow.receiveResult(
                        started.intent,
                        Activity.RESULT_OK,
                        new Intent().setData(Uri.fromFile(csvFile)));
            });

            onView(withText(containsString("Histórico CSV salvo"))).check(matches(isDisplayed()));
            String writtenCsv = Files.readString(csvFile.toPath(), StandardCharsets.UTF_8);
            assertTrue(writtenCsv.contains("local_date,time_zone,session_name,"));
            assertTrue(writtenCsv.contains("Push Dia A"));
            assertTrue(writtenCsv.contains(",80000,80,kg,10,"));
        }
    }

    @Test
    public void exportsBodyMeasurementsCsvViaDocumentPicker() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        BodyMeasurementEntity bm = new BodyMeasurementEntity();
        bm.id = "bm-flow-1";
        bm.ownerUserId = userId;
        bm.measuredAt = 4000L;
        bm.localDate = "2026-09-21";
        bm.source = "MANUAL";
        bm.createdAt = 4000L;
        bm.updatedAt = 4000L;
        bm.syncStatus = SyncStatus.PENDING;
        syncDao.insertBodyMeasurement(bm);

        BodyMetricValueEntity weight = new BodyMetricValueEntity();
        weight.id = "bmv-flow-1";
        weight.measurementId = bm.id;
        weight.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
        weight.value = 78_250.0;
        syncDao.insertBodyMetricValues(Collections.singletonList(weight));

        File bodyCsvFile = tempFolder.newFile("body.csv");

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.btn_export_body_csv)).perform(scrollTo(), click());

            scenario.onActivity(activity -> {
                ShadowActivity shadow = Shadows.shadowOf(activity);
                ShadowActivity.IntentForResult started = shadow.getNextStartedActivityForResult();
                assertNotNull(started);
                assertEquals(Intent.ACTION_CREATE_DOCUMENT, started.intent.getAction());
                assertEquals("text/csv", started.intent.getType());
                assertEquals("flowgym-medidas-2026-09-21.csv",
                        started.intent.getStringExtra(Intent.EXTRA_TITLE));
                shadow.receiveResult(
                        started.intent,
                        Activity.RESULT_OK,
                        new Intent().setData(Uri.fromFile(bodyCsvFile)));
            });

            onView(withText(containsString("Medidas corporais salvas"))).check(matches(isDisplayed()));
            String writtenCsv = Files.readString(bodyCsvFile.toPath(), StandardCharsets.UTF_8);
            assertTrue(writtenCsv.contains("measurement_id,local_date,measured_at_epoch_ms,"));
            assertTrue(writtenCsv.contains("bm-flow-1,2026-09-21,4000,MANUAL,,78250,78.25,kg,"));
        }
    }

    @Test
    public void importJsonBackupShowsPreviewAndCancelingWritesNothing() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        File backupFile = tempFolder.newFile("backup-cancel.json");
        Files.writeString(backupFile.toPath(), sampleBackupJson("sess-cancel", "Treino Cancelado"), StandardCharsets.UTF_8);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.btn_import_json)).perform(scrollTo(), click());

            scenario.onActivity(activity -> {
                ShadowActivity shadow = Shadows.shadowOf(activity);
                ShadowActivity.IntentForResult started = shadow.getNextStartedActivityForResult();
                assertNotNull(started);
                assertEquals(Intent.ACTION_OPEN_DOCUMENT, started.intent.getAction());
                assertTrue(Arrays.asList(started.intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES))
                        .contains("application/json"));
                shadow.receiveResult(
                        started.intent,
                        Activity.RESULT_OK,
                        new Intent().setData(Uri.fromFile(backupFile)));
            });

            onView(withText(R.string.settings_import_preview_title)).inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click());

            assertEquals(null, syncDao.findSessionAny("sess-cancel", userId));
        }
    }

    @Test
    public void importJsonBackupConfirmsPreviewRestoresDataAndShowsFeedback() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String userId = container.database.metadataDao().get(AppMetadataEntity.KEY_CURRENT_USER_ID);
        SyncDao syncDao = container.database.syncDao();

        File backupFile = tempFolder.newFile("backup-confirm.json");
        Files.writeString(backupFile.toPath(), sampleBackupJson("sess-restored", "Push Restaurado"), StandardCharsets.UTF_8);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.btn_import_json)).perform(scrollTo(), click());

            scenario.onActivity(activity -> {
                ShadowActivity shadow = Shadows.shadowOf(activity);
                ShadowActivity.IntentForResult started = shadow.getNextStartedActivityForResult();
                assertNotNull(started);
                shadow.receiveResult(
                        started.intent,
                        Activity.RESULT_OK,
                        new Intent().setData(Uri.fromFile(backupFile)));
            });

            onView(withText(R.string.settings_import_confirm_action)).inRoot(isDialog()).perform(click());

            onView(withText(containsString("Restauração concluída"))).check(matches(isDisplayed()));
            WorkoutSessionEntity restored = syncDao.findSessionAny("sess-restored", userId);
            assertNotNull(restored);
            assertEquals("Push Restaurado", restored.name);
        }
    }

    @Test
    public void importJsonBackupShowsErrorForInvalidJson() throws Exception {
        File corruptFile = tempFolder.newFile("corrupt.json");
        Files.writeString(corruptFile.toPath(), "{not-valid-json", StandardCharsets.UTF_8);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.btn_import_json)).perform(scrollTo(), click());

            scenario.onActivity(activity -> {
                ShadowActivity shadow = Shadows.shadowOf(activity);
                ShadowActivity.IntentForResult started = shadow.getNextStartedActivityForResult();
                assertNotNull(started);
                shadow.receiveResult(
                        started.intent,
                        Activity.RESULT_OK,
                        new Intent().setData(Uri.fromFile(corruptFile)));
            });

            onView(withText(R.string.settings_import_error_invalid)).check(matches(isDisplayed()));
        }
    }

    private static String sampleBackupJson(String sessionId, String sessionName) {
        return "{\n"
                + "  \"schemaVersion\": 1,\n"
                + "  \"exportedAtEpochMs\": 2000,\n"
                + "  \"exportedOnLocalDate\": \"2026-09-21\",\n"
                + "  \"displayWeightUnit\": \"KILOGRAM\",\n"
                + "  \"displayName\": null,\n"
                + "  \"settings\": [],\n"
                + "  \"customExercises\": [],\n"
                + "  \"templates\": [],\n"
                + "  \"completedSessions\": [\n"
                + "    {\n"
                + "      \"id\": \"" + sessionId + "\",\n"
                + "      \"templateId\": null,\n"
                + "      \"name\": \"" + sessionName + "\",\n"
                + "      \"localDate\": \"2026-09-21\",\n"
                + "      \"timeZone\": \"America/Sao_Paulo\",\n"
                + "      \"startedAtMs\": 1000,\n"
                + "      \"endedAtMs\": 2000,\n"
                + "      \"totalPausedMs\": 0,\n"
                + "      \"rating\": null,\n"
                + "      \"notes\": null,\n"
                + "      \"routineId\": null,\n"
                + "      \"routineDate\": null,\n"
                + "      \"groups\": [],\n"
                + "      \"exercises\": []\n"
                + "    }\n"
                + "  ],\n"
                + "  \"bodyMeasurements\": [],\n"
                + "  \"personalRecords\": [],\n"
                + "  \"routines\": [],\n"
                + "  \"goals\": [],\n"
                + "  \"achievements\": []\n"
                + "}";
    }

    private static void seedCompletedSession(AppContainer container, String userId) {
        SyncDao syncDao = container.database.syncDao();
        String exId = container.database.exerciseDao().findSystemExercisesWithCode().get(0).id;

        WorkoutSessionEntity s = new WorkoutSessionEntity();
        s.id = "s-exp-1";
        s.ownerUserId = userId;
        s.name = "Push Dia A";
        s.status = SessionStatus.COMPLETED;
        s.startedAt = 1000L;
        s.endedAt = 2000L;
        s.timeZone = "America/Sao_Paulo";
        s.localDate = "2026-09-21";
        s.totalPausedMs = 0L;
        s.createdAt = 1000L;
        s.updatedAt = 2000L;
        s.syncStatus = SyncStatus.PENDING;
        syncDao.insertSession(s);

        SessionExerciseEntity se = new SessionExerciseEntity();
        se.id = "se-exp-1";
        se.sessionId = s.id;
        se.exerciseId = exId;
        se.position = 0;
        se.exerciseName = "Supino reto com barra";
        se.trackingType = TrackingType.WEIGHT_REPS;
        se.loadBasis = LoadBasis.TOTAL;
        se.implementCount = 1;
        se.laterality = Laterality.BILATERAL;
        se.sideMode = SideMode.COMBINED;
        se.restSeconds = 90;
        syncDao.insertSessionExercises(Collections.singletonList(se));

        SetLogEntity sl = new SetLogEntity();
        sl.id = "sl-exp-1";
        sl.sessionExerciseId = se.id;
        sl.position = 0;
        sl.plannedRestSeconds = 90;
        sl.weightGrams = 80_000L;
        sl.reps = 10;
        sl.status = SetStatus.COMPLETED;
        sl.completedAt = 1500L;
        syncDao.insertSetLogs(Collections.singletonList(sl));
    }
}
