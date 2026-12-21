package io.github.thiagojosetj.gym.service;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.data.repository.ActiveSessionRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.session.SessionHeader;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;

/**
 * Keeps the workout visible and its rest alert alive while the app is in the background (ACT-07).
 *
 * <p>It is a <em>projection</em>, never a precondition: the session lives in the database, the
 * service only renders it. If it cannot start, or notifications are denied, the workout still logs
 * every set - which is why the start is wrapped in a try/catch and why nothing here holds state.
 *
 * <p>WorkManager would be the wrong tool: this is not deferrable work that may run later, it is a
 * user-visible activity happening right now that must survive the app going to the background.
 * A rest of 90 s also cannot wait for WorkManager's 15-minute minimum, and exact alarms are
 * restricted to alarm-clock and calendar apps.
 */
public class ActiveWorkoutService extends Service {

    static final String EXTRA_SESSION_ID = "workout_session_id";
    public static final String ACTION_PAUSE = "io.github.thiagojosetj.gym.action.PAUSE";
    public static final String ACTION_RESUME = "io.github.thiagojosetj.gym.action.RESUME";

    private static final String TAG = "ActiveWorkoutService";

    private ActiveSessionRepository sessions;
    private SettingsRepository settings;
    private UiPreferences preferences;
    private LiveData<SessionHeader> header;
    private Observer<SessionHeader> observer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    @Nullable
    private Runnable pendingAlert;
    /** Held only while a rest counts down: postDelayed does not advance while the CPU is suspended. */
    @Nullable
    private PowerManager.WakeLock restWakeLock;
    /** True once the database has actually answered; before that, "no session" means "not yet". */
    private boolean headerDelivered;
    /** Claim currently in flight, so a re-render cannot enqueue the same expiration twice. */
    @Nullable
    private RestKey claimingRest;
    private boolean destroyed;
    private record RestKey(String sessionId, String setId, long end) {}
    private boolean foregroundStarted;

    /**
     * Starts (or refreshes) the service. Call only from the foreground: Android forbids starting a
     * foreground service from the background, and a workout always starts with the user looking.
     */
    public static void start(Context context) {
        Intent intent = new Intent(context.getApplicationContext(), ActiveWorkoutService.class);
        try {
            ContextCompat.startForegroundService(context.getApplicationContext(), intent);
        } catch (RuntimeException e) {
            // e.g. ForegroundServiceStartNotAllowedException: the session keeps working regardless.
            Log.w(TAG, "Could not start the workout service", e);
        }
    }

    public static void stop(Context context) {
        try {
            context.getApplicationContext().stopService(
                    new Intent(context.getApplicationContext(), ActiveWorkoutService.class));
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not stop the workout service", e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        AppContainer app = ((GymApplication) getApplication()).container();
        sessions = app.activeSessions;
        settings = app.settings;
        preferences = app.uiPreferences;
        WorkoutNotifications.createChannel(this);
        header = sessions.observeActiveHeader();
        observer = session -> {
            // The observer only runs once the query has answered, so a null HERE really means "no
            // workout" - unlike a null read from getValue() during onStartCommand, which usually just
            // means Room has not replied yet.
            headerDelivered = true;
            render(session);
        };
        header.observeForever(observer);
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        // Must promote immediately, before any database read: the platform gives a few seconds.
        promote(WorkoutNotifications.placeholder(this));

        String action = intent == null ? null : intent.getAction();
        if (ACTION_PAUSE.equals(action) || ACTION_RESUME.equals(action)) {
            // Use the session that issued the immutable action, even on a cold service start.
            // A delayed tap for a finished workout must never pause the next one.
            String requested = intent.getStringExtra(EXTRA_SESSION_ID);
            if (requested != null) {
                if (ACTION_PAUSE.equals(action)) {
                    sessions.pause(requested, () -> {}, error -> Log.w(TAG, "Pause failed"));
                } else {
                    sessions.resume(requested, () -> {}, error -> Log.w(TAG, "Resume failed"));
                }
            }
        }
        // START_STICKY: after being killed the service comes back and the observer asks the database
        // whether there is still a workout. It deliberately does NOT stop on a null value here: Room
        // answers on its own executor, so at this point the value is usually still missing, and
        // treating that as "no workout" killed the service right after every start. It never failed
        // under Robolectric, where the query is synchronous (found in review, 28/09/2026).
        SessionHeader current = header.getValue();
        if (current != null) {
            render(current);
        }
        return START_STICKY;
    }

    /** Draws the current state, or stops once the database has said there is no workout. */
    private void render(@Nullable SessionHeader session) {
        if (session == null) {
            RestCompletionNotification.cancel(this);
            if (headerDelivered) {
                stopForegroundAndSelf();
            }
            return;
        }
        promote(WorkoutNotifications.of(this, session, now()));
        scheduleRestAlert(session);
    }

    /**
     * One delayed alert, derived from the stored end instant. Re-derived on every render, so a
     * pause, an adjustment or a skip simply reschedules it.
     */
    private void scheduleRestAlert(SessionHeader session) {
        if (pendingAlert != null) {
            handler.removeCallbacks(pendingAlert);
            pendingAlert = null;
        }
        if (session.isPaused()) {
            RestCompletionNotification.cancel(this);
            releaseWakeLock();
            return;
        }
        String restSetId = session.restSetLogId();
        if (restSetId == null) {
            releaseWakeLock();
            return;
        }
        if (session.restEndsAt() == null) {
            RestCompletionNotification.cancel(this);
            releaseWakeLock();
            return;
        }
        RestKey key = new RestKey(session.id(), restSetId, session.restEndsAt());
        if (key.equals(claimingRest)) {
            releaseWakeLock();
            return;
        }
        RestCompletionNotification.cancel(this);
        long remaining = Math.max(0L, session.restRemainingMs(now()));
        pendingAlert = () -> {
            pendingAlert = null;
            claimingRest = key;
            releaseWakeLock();
            settings.loadSettings(values -> finishRest(key, values), error -> {
                Log.w(TAG, "Could not read the alert settings");
                finishRest(key, null);
            });
        };
        holdCpuUntilRestEnds(remaining);
        handler.postDelayed(pendingAlert, remaining);
    }

    private void finishRest(RestKey key, @Nullable AppSettings alertSettings) {
        sessions.restFinished(key.sessionId(), key.setId(), key.end(), claimed -> {
            if (key.equals(claimingRest)) {
                claimingRest = null;
            }
            SessionHeader current = header.getValue();
            if (!claimed && !destroyed && current != null && current.isResting(now())
                    && !current.isPaused()) {
                // A clock correction or extension may have moved the deadline after the timer ran.
                scheduleRestAlert(current);
            }
            if (!claimed || destroyed || current == null
                    || !key.sessionId().equals(current.id()) || current.isPaused()
                    || (current.restSetLogId() != null
                        && (!key.setId().equals(current.restSetLogId())
                            || !Long.valueOf(key.end()).equals(current.restEndsAt())))
                    || now() - key.end() >= RestCompletionNotification.MAX_AGE_MS) {
                return;
            }
            if (alertSettings != null) {
                RestAlert.fire(this, alertSettings);
            }
            if (preferences.restNotificationEnabled()) {
                long remaining = RestCompletionNotification.MAX_AGE_MS - Math.max(0L, now() - key.end());
                RestCompletionNotification.show(this, remaining);
            }
        }, error -> {
            if (key.equals(claimingRest)) {
                claimingRest = null;
            }
            Log.w(TAG, "Could not clear the finished rest");
        });
    }

    /**
     * The message queue is driven by uptimeMillis, which stops while the device is suspended, so a
     * 90 s rest could ring minutes late with the phone in a pocket. A short wake lock for exactly the
     * remaining rest is the honest fix: exact alarms are restricted to alarm-clock apps, and every
     * other number in this feature already comes from wall-clock timestamps.
     */
    private void holdCpuUntilRestEnds(long remainingMs) {
        releaseWakeLock();
        if (remainingMs <= 0) {
            return;
        }
        PowerManager power = ContextCompat.getSystemService(this, PowerManager.class);
        if (power == null) {
            return;
        }
        try {
            restWakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FlowGym:rest");
            restWakeLock.setReferenceCounted(false);
            // With a timeout: a leaked lock would drain the battery all day.
            restWakeLock.acquire(remainingMs + 2_000L);
        } catch (RuntimeException e) {
            restWakeLock = null;
            Log.w(TAG, "Could not hold the CPU for the rest countdown", e);
        }
    }

    private void releaseWakeLock() {
        if (restWakeLock == null) {
            return;
        }
        try {
            if (restWakeLock.isHeld()) {
                restWakeLock.release();
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not release the rest wake lock", e);
        }
        restWakeLock = null;
    }

    private void promote(android.app.Notification notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(this, WorkoutNotifications.NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH);
            } else {
                ServiceCompat.startForeground(this, WorkoutNotifications.NOTIFICATION_ID, notification, 0);
            }
            foregroundStarted = true;
        } catch (RuntimeException e) {
            // A denied POST_NOTIFICATIONS, or a foreground-service type the device refuses. The
            // platform armed a watchdog when start() was called and kills the app if the service
            // never promotes itself, so the only safe move is to stop: the workout then carries on
            // without a notification, which is exactly what ADR-0034 promises.
            Log.w(TAG, "Could not show the workout notification; stopping the service", e);
            foregroundStarted = false;
            stopSelf();
        }
    }

    private void stopForegroundAndSelf() {
        if (foregroundStarted) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
            foregroundStarted = false;
        }
        stopSelf();
    }

    private long now() {
        return ((GymApplication) getApplication()).container().clock.millis();
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        RestCompletionNotification.cancel(this);
        if (pendingAlert != null) {
            handler.removeCallbacks(pendingAlert);
            pendingAlert = null;
        }
        releaseWakeLock();
        if (header != null && observer != null) {
            header.removeObserver(observer);
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null; // started service only
    }
}
