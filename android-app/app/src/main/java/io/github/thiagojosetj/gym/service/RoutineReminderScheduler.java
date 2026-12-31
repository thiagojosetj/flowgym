package io.github.thiagojosetj.gym.service;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.routine.PlannedDay;
import io.github.thiagojosetj.gym.domain.routine.RoutineEngine;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderPolicy;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository.Choice;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository.Snapshot;
import io.github.thiagojosetj.gym.ui.MainActivity;

/** One inexact, local alarm at a time. All schedule and delivery work is serialized with writes. */
public final class RoutineReminderScheduler {

    static final String CHANNEL_ID = "routine_reminders";
    static final String ACTION_FIRE = "io.github.thiagojosetj.gym.ROUTINE_REMINDER";
    static final String EXTRA_DATE = "workout_day";
    static final String EXTRA_TRIGGER = "trigger_at";
    static final int NOTIFICATION_ID = 1002;
    private static final int ALARM_REQUEST = 2001;

    record Alarm(long workoutDay, long triggerMillis) {}
    private record Posted(Alarm alarm, String routineId, String templateId) {}

    private final Context context;
    private final AppContainer app;
    private final AlarmManager alarms;
    private final NotificationManager notifications;
    @Nullable private Alarm scheduled;
    @Nullable private Posted posted;
    private boolean notificationStateKnown;
    @Nullable private LiveData<Snapshot> observations;
    private volatile boolean closed;
    private final Handler retryHandler = new Handler(Looper.getMainLooper());
    private final Runnable retry = this::refresh;
    private static final long RETRY_DELAY_MS = 15 * 60 * 1000L;
    private final Observer<Snapshot> routineObserver = this::onSnapshot;

    public RoutineReminderScheduler(Context context, AppContainer app) {
        this.context = context.getApplicationContext();
        this.app = app;
        alarms = context.getSystemService(AlarmManager.class);
        notifications = context.getSystemService(NotificationManager.class);
    }

    @MainThread
    public void start() {
        if (closed || observations != null) {
            return;
        }
        if (notifications != null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.routine_reminder_channel),
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setLockscreenVisibility(NotificationCompat.VISIBILITY_PRIVATE);
            try {
                notifications.createNotificationChannel(channel);
            } catch (RuntimeException ignored) {
                // Notification service failure must never prevent launching the workout app.
            }
        }
        // Each observable value comes from the repository's transactional disk read.
        // Delivery and external time changes still perform fresh reads before acting.
        observations = app.routines.observe();
        observations.observeForever(routineObserver);
    }

    private void onSnapshot(@Nullable Snapshot snapshot) {
        if (!closed) {
            app.executors.diskIO().execute(() -> {
                if (!closed) {
                    if (snapshot == null) {
                        if (alarms != null) cancelAlarm();
                        clearNotification();
                        retryLater();
                    } else {
                        retryHandler.removeCallbacks(retry);
                        reconcile(snapshot, false);
                    }
                }
            });
        }
    }

    /** Detaches the process-lifetime observer when its owning container is disposed. */
    @MainThread
    public void close() {
        closed = true;
        retryHandler.removeCallbacks(retry);
        if (observations != null) {
            observations.removeObserver(routineObserver);
            observations = null;
        }
    }

    public static boolean notificationsAllowed(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null || !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                return false;
            }
            NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
            return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public void refresh() {
        if (!closed) {
            app.executors.diskIO().execute(() -> {
                if (!closed) {
                    Snapshot snapshot = readForReminder();
                    if (snapshot != null) reconcile(snapshot, false);
                }
            });
        }
    }

    /** Broadcasts must stay active until the fresh database read and alarm update have finished. */
    void onBroadcast(Intent intent, Runnable finished) {
        app.executors.diskIO().execute(() -> {
            try {
                if (closed) {
                    return;
                }
                Snapshot snapshot = readForReminder();
                if (snapshot == null) return;
                if (ACTION_FIRE.equals(intent.getAction())) {
                    Alarm received = new Alarm(intent.getLongExtra(EXTRA_DATE, Long.MIN_VALUE),
                            intent.getLongExtra(EXTRA_TRIGGER, Long.MIN_VALUE));
                    if (received.equals(scheduled)) {
                        scheduled = null;
                    }
                    deliver(snapshot, received);
                    reconcile(snapshot, false);
                } else {
                    reconcile(snapshot, true);
                }
            } finally {
                finished.run();
            }
        });
    }

    /** A corrupt plan cannot authorize a notification or keep an old alarm alive. */
    @Nullable
    private Snapshot readForReminder() {
        try {
            Snapshot snapshot = app.routines.readSnapshot();
            retryHandler.removeCallbacks(retry);
            return snapshot;
        } catch (RuntimeException unavailable) {
            android.util.Log.w("RoutineReminder", "Routine unavailable, reminder cancelled");
            if (alarms != null) cancelAlarm();
            clearNotification();
            retryLater();
            return null;
        }
    }

    // A transient read failure may not cause another Room invalidation.
    private void retryLater() {
        if (closed) return;
        retryHandler.removeCallbacks(retry);
        retryHandler.postDelayed(retry, RETRY_DELAY_MS);
    }

    void reconcile(Snapshot snapshot, boolean reset) {
        Instant now = app.clock.instant();
        ZoneId zone = app.currentZone();
        clearObsoleteNotification(snapshot, now, zone);
        if (alarms == null) {
            return;
        }
        if (snapshot.routine() == null || snapshot.reminder() == null
                || !snapshot.reminder().enabled() || snapshot.templates().isEmpty()) {
            cancelAlarm();
            return;
        }

        // An inexact alarm can arrive late. An unrelated Room invalidation must not cancel
        // an already due alarm while its workout is still applicable.
        if (!reset && scheduled != null && scheduled.triggerMillis() <= now.toEpochMilli()
                && applicable(snapshot, scheduled, now, zone) != null) {
            return;
        }
        RoutineReminderPolicy.NextReminder next = RoutineReminderPolicy.nextReminder(
                snapshot.routine(), snapshot.adjustments(), snapshot.sessions(), snapshot.reminder(),
                LocalDateTime.ofInstant(now, zone));
        // During a fall-back overlap, a later local time can map to an instant already
        // passed. Advance past that local trigger instead of rearming a past alarm.
        if (next != null && !next.triggerAt().atZone(zone).toInstant().isAfter(now)) {
            next = RoutineReminderPolicy.nextReminder(snapshot.routine(), snapshot.adjustments(),
                    snapshot.sessions(), snapshot.reminder(), next.triggerAt());
        }
        if (next == null) {
            cancelAlarm();
            return;
        }
        Alarm candidate = new Alarm(next.workoutDate().toEpochDay(),
                next.triggerAt().atZone(zone).toInstant().toEpochMilli());
        if (!reset && candidate.equals(scheduled)) {
            return;
        }
        cancelAlarm();
        Intent intent = alarmIntent().putExtra(EXTRA_DATE, candidate.workoutDay())
                .putExtra(EXTRA_TRIGGER, candidate.triggerMillis());
        try {
            PendingIntent alarm = PendingIntent.getBroadcast(context, ALARM_REQUEST, intent,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT);
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, candidate.triggerMillis(), alarm);
            scheduled = candidate;
        } catch (RuntimeException ignored) {
            // A later refresh can retry. Training data and reminder preferences remain intact.
            cancelAlarm();
        }
    }

    private Intent alarmIntent() {
        return new Intent(context, RoutineReminderReceiver.class).setAction(ACTION_FIRE);
    }

    private void cancelAlarm() {
        scheduled = null;
        try {
            PendingIntent existing = PendingIntent.getBroadcast(context, ALARM_REQUEST, alarmIntent(),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT
                            | PendingIntent.FLAG_NO_CREATE);
            if (existing != null) {
                try {
                    alarms.cancel(existing);
                } finally {
                    existing.cancel();
                }
            }
        } catch (RuntimeException ignored) {
            // The receiver always revalidates any alarm the platform still delivers.
        }
    }

    private void clearObsoleteNotification(Snapshot snapshot, Instant now, ZoneId zone) {
        if (posted != null) {
            PlannedDay current = applicable(snapshot, posted.alarm(), now, zone);
            if (current != null && Objects.equals(posted.routineId(), snapshot.routine().id())
                    && Objects.equals(posted.templateId(), current.templateId())) {
                return;
            }
        }
        clearNotification();
    }

    private void clearNotification() {
        if (posted == null && notificationStateKnown) {
            return;
        }
        // After a process restart the original notification cannot be revalidated from memory.
        posted = null;
        notificationStateKnown = false;
        if (notifications != null) {
            try {
                notifications.cancel(NOTIFICATION_ID);
                notificationStateKnown = true;
            } catch (RuntimeException ignored) {
                // Notification service failure cannot interrupt a workout.
            }
        }
    }

    /** Rebuild the resolved day from current data. The alarm carries dates, never workout names. */
    @Nullable
    static PlannedDay applicable(Snapshot snapshot, Alarm alarm, Instant now, ZoneId zone) {
        if (snapshot.routine() == null || snapshot.reminder() == null
                || !snapshot.reminder().enabled()
                || alarm.triggerMillis() > now.toEpochMilli()
                || alarm.workoutDay() == Long.MIN_VALUE) {
            return null;
        }
        LocalDate workoutDate = LocalDate.ofEpochDay(alarm.workoutDay());
        LocalDate today = now.atZone(zone).toLocalDate();
        if (workoutDate.isBefore(today)) {
            return null;
        }
        long expected = LocalDateTime.of(workoutDate, snapshot.reminder().reminderTime())
                .minusMinutes(snapshot.reminder().leadMinutes()).atZone(zone).toInstant().toEpochMilli();
        if (expected != alarm.triggerMillis()) {
            return null;
        }
        PlannedDay day = RoutineEngine.dayAt(snapshot.routine(), snapshot.adjustments(),
                snapshot.sessions(), workoutDate, today);
        if (!day.isWorkoutDay() || (day.status() != PlannedDay.DayStatus.PENDING
                && day.status() != PlannedDay.DayStatus.UPCOMING)) {
            return null;
        }
        return availableTemplate(snapshot, day.templateId()) == null ? null : day;
    }

    @Nullable
    private static Choice availableTemplate(Snapshot snapshot, String templateId) {
        for (Choice template : snapshot.templates()) {
            if (template.id().equals(templateId)) {
                return template;
            }
        }
        return null;
    }

    void deliver(Snapshot snapshot, Alarm alarm) {
        Instant now = app.clock.instant();
        ZoneId zone = app.currentZone();
        PlannedDay day = applicable(snapshot, alarm, now, zone);
        if (day == null || notifications == null || !notificationsAllowed(context)) {
            return;
        }
        Choice template = availableTemplate(snapshot, day.templateId());
        if (template == null) {
            return;
        }
        String label = day.label() == null ? template.name() : day.label();
        int title = day.date().equals(now.atZone(zone).toLocalDate())
                ? R.string.routine_reminder_today : R.string.routine_reminder_upcoming;
        try {
            PendingIntent open = PendingIntent.getActivity(context, NOTIFICATION_ID,
                    new Intent(context, MainActivity.class)
                            .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder generic = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_fitness)
                    .setContentTitle(context.getString(R.string.routine_reminder_channel))
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
            NotificationCompat.Builder notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_fitness)
                    .setContentTitle(context.getString(title, label))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(generic.build());
            // Permission may have changed since notificationsAllowed was checked.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            notifications.notify(NOTIFICATION_ID, notification.build());
            posted = new Posted(alarm, snapshot.routine().id(), day.templateId());
            notificationStateKnown = true;
        } catch (RuntimeException ignored) {
            // Permission can be revoked, or the service can become unavailable during delivery.
        }
    }
}
