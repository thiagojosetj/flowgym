package io.github.thiagojosetj.gym.service;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.ui.MainActivity;

/** A short-lived, silent alert independent of the rest's sound and vibration choices. */
public final class RestCompletionNotification {
    static final String CHANNEL_ID = "rest_completion";
    static final int NOTIFICATION_ID = 1003;
    static final long MAX_AGE_MS = 60_000;

    private RestCompletionNotification() {}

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

    static void show(Context context, long remainingMs) {
        if (remainingMs <= 0 || !notificationsAllowed(context)) {
            return;
        }
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) {
                return;
            }
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                        context.getString(R.string.rest_completion_channel), NotificationManager.IMPORTANCE_LOW);
                channel.setLockscreenVisibility(NotificationCompat.VISIBILITY_PRIVATE);
                channel.setSound(null, null);
                channel.enableVibration(false);
                channel.setShowBadge(false);
                manager.createNotificationChannel(channel);
            }
            PendingIntent open = PendingIntent.getActivity(context, NOTIFICATION_ID,
                    new Intent(context, MainActivity.class)
                            .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            NotificationCompat.Builder generic = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_fitness)
                    .setContentTitle(context.getString(R.string.rest_completion_public_title))
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
            NotificationCompat.Builder alert = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_fitness)
                    .setContentTitle(context.getString(R.string.rest_completion_title))
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(generic.build())
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setSilent(true)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(true)
                    .setTimeoutAfter(Math.min(remainingMs, MAX_AGE_MS))
                    .setContentIntent(open);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            manager.notify(NOTIFICATION_ID, alert.build());
        } catch (RuntimeException ignored) {
            // No notification service failure can prevent recording a set.
        }
    }

    public static void cancel(Context context) {
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.cancel(NOTIFICATION_ID);
            }
        } catch (RuntimeException ignored) {
            // The platform will expire the notification via its timeout.
        }
    }
}
