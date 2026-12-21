package io.github.thiagojosetj.gym.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Looper;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.core.content.ContextCompat;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowService;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * What can honestly be proven about the workout service on the JVM: that it only exists while the
 * database says a workout does, that it promotes itself immediately, and that a notification action
 * changes the session.
 *
 * <p>What Robolectric does NOT enforce - the API 34+ foreground-service type rules - is exactly why
 * there is also a device test, and why the service is written so a failure to start costs only the
 * notification (docs/ROADMAP.md).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR")
public class ActiveWorkoutServiceTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppContainer app;

    @Before
    public void setUp() {
        app = ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }

    @Test
    public void withNoWorkoutTheServiceStopsItself() {
        ServiceController<ActiveWorkoutService> controller =
                Robolectric.buildService(ActiveWorkoutService.class).create();

        controller.startCommand(0, 0);

        ShadowService shadow = org.robolectric.Shadows.shadowOf(controller.get());
        assertTrue("nothing to show: it must not linger", shadow.isStoppedBySelf());
        controller.destroy();
    }

    @Test
    public void whileAWorkoutRunsItShowsAnOngoingNotification() throws Exception {
        String sessionId = startSession("Push A");

        ServiceController<ActiveWorkoutService> controller =
                Robolectric.buildService(ActiveWorkoutService.class).create();
        controller.startCommand(0, 0);

        ShadowService shadow = org.robolectric.Shadows.shadowOf(controller.get());
        assertEquals(false, shadow.isStoppedBySelf());
        Notification notification = shadow.getLastForegroundNotification();
        assertNotNull("the service must promote itself immediately", notification);
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility);
        assertNotNull(notification.publicVersion);
        assertEquals(context().getString(R.string.session_title),
                notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString());

        NotificationManager manager = ContextCompat.getSystemService(
                ApplicationProvider.getApplicationContext(), NotificationManager.class);
        assertNotNull(manager);
        assertNotNull("the channel must exist before posting",
                manager.getNotificationChannel(WorkoutNotifications.CHANNEL_ID));

        // Finishing the session elsewhere takes the service down with it.
        AtomicReference<Boolean> discarded = new AtomicReference<>(false);
        app.activeSessions.discard(sessionId, () -> discarded.set(true), this::fail);
        assertTrue(discarded.get());
        assertTrue(shadow.isStoppedBySelf());
        controller.destroy();
    }

    @Test
    public void theNotificationCanPauseAndResumeTheWorkout() throws Exception {
        String sessionId = startSession("Push A");
        ServiceController<ActiveWorkoutService> controller =
                Robolectric.buildService(ActiveWorkoutService.class).create();
        controller.startCommand(0, 0);

        Notification first = shadowOf(controller.get()).getLastForegroundNotification();
        Intent pause = shadowOf(first.actions[1].actionIntent).getSavedIntent();
        assertEquals(sessionId, pause.getStringExtra(ActiveWorkoutService.EXTRA_SESSION_ID));
        controller.get().onStartCommand(pause, 0, 0);
        assertTrue(LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader()).isPaused());

        Notification paused = shadowOf(controller.get()).getLastForegroundNotification();
        controller.get().onStartCommand(shadowOf(paused.actions[1].actionIntent).getSavedIntent(), 0, 0);
        assertEquals(false, LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader()).isPaused());

        app.activeSessions.discard(sessionId, () -> {
        }, this::fail);
        controller.destroy();
    }

    @Test
    public void anOldNotificationCannotPauseTheNextSession() throws Exception {
        String previous = startSession("A");
        ServiceController<ActiveWorkoutService> service =
                Robolectric.buildService(ActiveWorkoutService.class).create();
        service.startCommand(0, 0);
        Notification posted = shadowOf(service.get()).getLastForegroundNotification();
        Intent delayed = shadowOf(posted.actions[1].actionIntent).getSavedIntent();
        app.activeSessions.discard(previous, () -> {}, this::fail);
        service.destroy();
        String next = startSession("B");
        service = Robolectric.buildService(ActiveWorkoutService.class).create();
        service.startCommand(0, 0);
        service.get().onStartCommand(delayed, 0, 0);
        assertEquals(false, LiveDataTestUtil.getOrAwaitValue(app.activeSessions.observeActiveHeader()).isPaused());
        app.activeSessions.discard(next, () -> {}, this::fail);
        service.destroy();
    }

    @Test
    public void deniedNotificationsNeverPreventFinishingTheRest() throws Exception {
        TestGymApplication application = ApplicationProvider.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            shadowOf(application.getSystemService(NotificationManager.class)).setNotificationsEnabled(false);
        }
        app.uiPreferences.setRestNotificationEnabled(true);
        app.settings.setRestSoundEnabled(false);
        app.settings.setRestVibrationEnabled(false);
        String id = startSession("Treino");
        var set = LiveDataTestUtil.getOrAwaitValue(app.activeSessions.observeSession(id))
                .exercises().get(0).sets().get(0);
        ServiceController<ActiveWorkoutService> service =
                Robolectric.buildService(ActiveWorkoutService.class).create();
        service.startCommand(0, 0);
        app.activeSessions.confirmSet(id, set.id(),
                new SetValues(Weight.ofGrams(20_000), 8, null, null, null), () -> {}, this::fail);
        application.clock().advanceSeconds(90);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(90));
        assertNull(LiveDataTestUtil.getOrAwaitValue(app.activeSessions.observeActiveHeader()).restSetLogId());
        assertNull(shadowOf(application.getSystemService(NotificationManager.class))
                .getNotification(RestCompletionNotification.NOTIFICATION_ID));
        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.activeSessions.observeSession(id))
                .exercises().get(0).sets().get(0).isCompleted());
        service.destroy();
    }

    @Test
    public void restNotificationIsOffUntilOptInAndDoesNotRepeatOrSurviveAnotherRest() throws Exception {
        TestGymApplication application = ApplicationProvider.getApplicationContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        }
        assertEquals(false, app.uiPreferences.restNotificationEnabled());
        app.settings.setRestSoundEnabled(false);
        app.settings.setRestVibrationEnabled(false);
        String sessionId = startSession("Privado");
        var sets = LiveDataTestUtil.getOrAwaitValue(app.activeSessions.observeSession(sessionId))
                .exercises().get(0).sets();
        ServiceController<ActiveWorkoutService> controller =
                Robolectric.buildService(ActiveWorkoutService.class).create();
        controller.startCommand(0, 0);
        NotificationManager manager = application.getSystemService(NotificationManager.class);
        app.activeSessions.confirmSet(sessionId, sets.get(0).id(),
                new SetValues(Weight.ofGrams(40_000), 12, null, null, null), () -> {}, this::fail);
        application.clock().advanceSeconds(90);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(90));
        assertNull(shadowOf(manager).getNotification(RestCompletionNotification.NOTIFICATION_ID));

        app.uiPreferences.setRestNotificationEnabled(true);
        app.activeSessions.confirmSet(sessionId, sets.get(1).id(),
                new SetValues(Weight.ofGrams(40_000), 12, null, null, null), () -> {}, this::fail);
        // A delayed runnable may reach us 59 seconds after the real deadline. The alert is
        // still useful briefly, but its lifetime is measured from the persisted rest end.
        application.clock().advanceSeconds(149);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(90));
        Notification alert = shadowOf(manager).getNotification(RestCompletionNotification.NOTIFICATION_ID);
        assertNotNull(alert);
        assertEquals(1_000L, alert.getTimeoutAfter());
        assertEquals(Notification.VISIBILITY_PRIVATE, alert.visibility);
        assertEquals(application.getString(R.string.rest_completion_title),
                alert.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
        assertEquals(application.getString(R.string.rest_completion_public_title),
                alert.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
        assertEquals(null, manager.getNotificationChannel(RestCompletionNotification.CHANNEL_ID).getSound());
        assertEquals(false, manager.getNotificationChannel(RestCompletionNotification.CHANNEL_ID).shouldVibrate());

        // The rest was consumed by the database, but a pause must still remove its alert.
        app.activeSessions.pause(sessionId, () -> {}, this::fail);
        assertNull(shadowOf(manager).getNotification(RestCompletionNotification.NOTIFICATION_ID));
        app.activeSessions.resume(sessionId, () -> {}, this::fail);

        // Re-rendering a cleared rest cannot post another alert.
        controller.get().onStartCommand(null, 0, 0);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertNull(shadowOf(manager).getNotification(RestCompletionNotification.NOTIFICATION_ID));
        app.activeSessions.confirmSet(sessionId, sets.get(2).id(),
                new SetValues(Weight.ofGrams(40_000), 12, null, null, null), () -> {}, this::fail);
        app.activeSessions.skipRest(sessionId, () -> {}, this::fail);
        application.clock().advanceSeconds(90);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(90));
        assertNull(shadowOf(manager).getNotification(RestCompletionNotification.NOTIFICATION_ID));
        controller.destroy();
    }

    // ------------------------------------------------------------------ helpers

    private static Context context() {
        return ApplicationProvider.getApplicationContext();
    }

    private String startSession(String templateName) throws Exception {
        String exerciseId = null;
        for (ExerciseSummary summary
                : LiveDataTestUtil.getOrAwaitValue(app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (summary.name().equals("Supino reto com barra")) {
                exerciseId = summary.id();
            }
        }
        assertNotNull(exerciseId);
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(java.util.Collections.singletonList(exerciseId), refs::set, this::fail);
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename(templateName);
        draft.addExercises(refs.get(), new TemplateDefaults(3, RepRange.exactly(12), 30, 90));
        AtomicReference<String> templateId = new AtomicReference<>();
        app.templates.save(draft, templateId::set, this::fail);

        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId.get(), sessionId::set, this::fail);
        assertNotNull(sessionId.get());
        return sessionId.get();
    }

    private void fail(Throwable error) {
        throw new AssertionError(error);
    }
}
