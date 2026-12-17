package io.github.thiagojosetj.gym.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowService;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.session.SessionClock;
import io.github.thiagojosetj.gym.domain.session.SessionHeader;
import io.github.thiagojosetj.gym.domain.session.SessionStatus;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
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

        controller.get().onStartCommand(new Intent(context(), ActiveWorkoutService.class)
                .setAction(ActiveWorkoutService.ACTION_PAUSE), 0, 0);
        assertTrue(LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader()).isPaused());

        controller.get().onStartCommand(new Intent(context(), ActiveWorkoutService.class)
                .setAction(ActiveWorkoutService.ACTION_RESUME), 0, 0);
        assertEquals(false, LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader()).isPaused());

        app.activeSessions.discard(sessionId, () -> {
        }, this::fail);
        controller.destroy();
    }

    @Test
    public void notificationActionBeforeInitialHeaderDeliveryRunsOnceHeaderArrives() throws Exception {
        String sessionId = startSession("Push A");
        SessionHeader initialHeader = LiveDataTestUtil.getOrAwaitValue(app.activeSessions.observeActiveHeader());

        // Pause action arrives before the initial Room header emission; it must apply once delivered.
        ServiceController<TestableWorkoutService> pauseController =
                Robolectric.buildService(TestableWorkoutService.class).create();
        pauseController.get().onStartCommand(new Intent(context(), TestableWorkoutService.class)
                .setAction(ActiveWorkoutService.ACTION_PAUSE), 0, 0);
        assertEquals(false, LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader()).isPaused());

        pauseController.get().liveHeader.setValue(initialHeader);
        SessionHeader pausedHeader = LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader());
        assertTrue(pausedHeader.isPaused());
        pauseController.destroy();

        // Same for ACTION_RESUME when a fresh service receives it before initial header emission.
        ServiceController<TestableWorkoutService> resumeController =
                Robolectric.buildService(TestableWorkoutService.class).create();
        resumeController.get().onStartCommand(new Intent(context(), TestableWorkoutService.class)
                .setAction(ActiveWorkoutService.ACTION_RESUME), 0, 0);
        assertTrue(LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader()).isPaused());

        resumeController.get().liveHeader.setValue(pausedHeader);
        assertEquals(false, LiveDataTestUtil.getOrAwaitValue(
                app.activeSessions.observeActiveHeader()).isPaused());
        resumeController.destroy();

        app.activeSessions.discard(sessionId, () -> {
        }, this::fail);
    }

    @Test
    public void restAlertRearmsWhenRestForSameSetIsExtended() {
        TestGymApplication testApp = ApplicationProvider.getApplicationContext();
        ServiceController<TestableWorkoutService> controller =
                Robolectric.buildService(TestableWorkoutService.class).create();
        TestableWorkoutService service = controller.get();
        service.immediateSettings = true;

        long baseNow = testApp.clock().millis();
        long firstEnd = baseNow + 10_000L;
        SessionHeader firstRest = new SessionHeader(
                "sess-1", null, "Push A", null, SessionStatus.ACTIVE,
                SessionClock.running(baseNow), "set-1", firstEnd, null);
        service.liveHeader.setValue(firstRest);

        testApp.clock().advance(Duration.ofSeconds(10));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertEquals(1, service.firedAlerts.get());

        // Re-render with identical set and rest end instant must not fire twice.
        service.liveHeader.setValue(firstRest);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertEquals(1, service.firedAlerts.get());

        // Extending the rest on the same set must rearm and fire once the new end instant passes.
        long extendedEnd = testApp.clock().millis() + 15_000L;
        SessionHeader extendedRest = new SessionHeader(
                "sess-1", null, "Push A", null, SessionStatus.ACTIVE,
                SessionClock.running(baseNow), "set-1", extendedEnd, null);
        service.liveHeader.setValue(extendedRest);

        testApp.clock().advance(Duration.ofSeconds(15));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(15));
        assertEquals(2, service.firedAlerts.get());

        controller.destroy();
    }

    @Test
    public void destroyedServiceDoesNotFireDelayedRestAlertCallback() {
        TestGymApplication testApp = ApplicationProvider.getApplicationContext();
        ServiceController<TestableWorkoutService> controller =
                Robolectric.buildService(TestableWorkoutService.class).create();
        TestableWorkoutService service = controller.get();
        service.immediateSettings = false;

        long baseNow = testApp.clock().millis();
        SessionHeader resting = new SessionHeader(
                "sess-1", null, "Push A", null, SessionStatus.ACTIVE,
                SessionClock.running(baseNow), "set-1", baseNow + 1_000L, null);
        service.liveHeader.setValue(resting);

        testApp.clock().advance(Duration.ofSeconds(1));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
        assertEquals(1, service.pendingSettingsCallbacks.size());
        assertEquals(0, service.firedAlerts.get());

        // Destroying the service before settings load completes must suppress the alert.
        controller.destroy();
        service.pendingSettingsCallbacks.get(0).accept(AppSettings.standard());
        assertEquals(0, service.firedAlerts.get());
    }

    public static class TestableWorkoutService extends ActiveWorkoutService {
        final MutableLiveData<SessionHeader> liveHeader = new MutableLiveData<>();
        final AtomicInteger firedAlerts = new AtomicInteger(0);
        final List<Consumer<AppSettings>> pendingSettingsCallbacks = new ArrayList<>();
        boolean immediateSettings = true;

        @Override
        LiveData<SessionHeader> observeHeader() {
            return liveHeader;
        }

        @Override
        void loadAlertSettings(Consumer<AppSettings> onSuccess, Consumer<Throwable> onError) {
            if (immediateSettings) {
                onSuccess.accept(AppSettings.standard());
            } else {
                pendingSettingsCallbacks.add(onSuccess);
            }
        }

        @Override
        void fireRestAlert(AppSettings values) {
            firedAlerts.incrementAndGet();
        }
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
