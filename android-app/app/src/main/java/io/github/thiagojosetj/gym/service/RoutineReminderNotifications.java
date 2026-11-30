package io.github.thiagojosetj.gym.service;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.ui.MainActivity;

/**
 * Planned-workout reminder notifications backed by {@link RoutineReminderWorker} (ROU-04).
 */
public final class RoutineReminderNotifications {

    public static final String CHANNEL_ID = "routine_reminders";
    public static final int NOTIFICATION_ID = 1002;

    private RoutineReminderNotifications() {
    }

    public static void createChannel(Context context) {
        NotificationManager manager = ContextCompat.getSystemService(
                context, NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.routine_reminder_channel),
                NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.routine_reminder_channel_description));
        manager.createNotificationChannel(channel);
    }

    /**
     * Posts today's reminder notification when permitted, returning silently if {@code POST_NOTIFICATIONS}
     * was not granted (PRODUCT_SPEC §16 / graceful permission denial).
     */
    public static boolean show(Context context, String workoutTitle,
                               @Nullable LocalTime scheduledTime) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        createChannel(context);
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        String body = scheduledTime != null
                ? context.getString(R.string.routine_reminder_body_scheduled,
                        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                                .withLocale(locale)
                                .format(scheduledTime))
                : context.getString(R.string.routine_reminder_body_default);

        Intent openIntent = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_fitness)
                .setContentTitle(context.getString(R.string.routine_reminder_title, workoutTitle))
                .setContentText(body)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build();

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification);
        return true;
    }
}
