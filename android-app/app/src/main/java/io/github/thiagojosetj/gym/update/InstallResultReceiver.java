package io.github.thiagojosetj.gym.update;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;

import androidx.core.content.IntentCompat;

import java.util.Map;

import io.github.thiagojosetj.gym.update.UpdateInstaller.Result;

/** Non-exported receiver. Only the pending intent handed to the current session has its attempt URI. */
public final class InstallResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!UpdateInstaller.ACTION.equals(intent.getAction()) || intent.getData() == null) return;
        synchronized (UpdateInstaller.class) {
            // A late callback must not finish a different session while it is being recorded.
            receiveCurrent(context, intent);
        }
    }

    private static void receiveCurrent(Context context, Intent intent) {
        SharedPreferences store = UpdateInstaller.resultStore(context);
        Map<String, ?> saved = store.getAll();
        if (!Result.INSTALLING.name().equals(saved.get(UpdateInstaller.RESULT_KEY))
                || !(saved.get(UpdateInstaller.ATTEMPT) instanceof String token) || token.isEmpty()
                || !token.equals(intent.getData().getLastPathSegment())
                || !(saved.get(UpdateInstaller.SESSION) instanceof Integer id)
                || id < 0 || id != intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) return;

        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // A background check must never open a system dialog. The user can retry manually.
            if (Boolean.FALSE.equals(saved.get(UpdateInstaller.AUTOMATIC)) && confirm(intent)) return;
            UpdateInstaller.abandon(context.getPackageManager().getPackageInstaller(), id);
            UpdateInstaller.finish(store, Result.CONFIRMATION_REQUIRED);
        } else {
            UpdateInstaller.finish(store, status == PackageInstaller.STATUS_SUCCESS
                    ? Result.INSTALLED : Result.FAILED);
        }
        UpdateInstaller.callback(context, token).cancel();
    }

    private static boolean confirm(Intent result) {
        Activity activity = UpdateInstaller.foregroundRequester();
        if (activity == null) return false;
        try {
            Intent confirmation = IntentCompat.getParcelableExtra(result, Intent.EXTRA_INTENT, Intent.class);
            if (confirmation == null) return false;
            activity.startActivity(confirmation);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
}
