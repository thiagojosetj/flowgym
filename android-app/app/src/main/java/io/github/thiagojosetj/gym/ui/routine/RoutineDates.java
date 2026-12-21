package io.github.thiagojosetj.gym.ui.routine;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

/** A day can change while Room is silent, including while the screen is in the background. */
final class RoutineDates {
    private RoutineDates() {}

    static void refreshWhileVisible(Fragment fragment, Runnable render) {
        Context context = fragment.requireContext().getApplicationContext();
        IntentFilter filter = new IntentFilter(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context unused, Intent intent) {
                render.run();
            }
        };
        fragment.getViewLifecycleOwner().getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override public void onStart(@NonNull LifecycleOwner owner) {
                ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
                render.run();
            }

            @Override public void onStop(@NonNull LifecycleOwner owner) {
                context.unregisterReceiver(receiver);
            }
        });
    }
}
