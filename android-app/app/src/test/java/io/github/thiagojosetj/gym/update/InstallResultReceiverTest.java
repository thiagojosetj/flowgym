package io.github.thiagojosetj.gym.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class)
public class InstallResultReceiverTest {
    @Test public void automaticConfirmationIsDeferredAndLateOrForeignCallbacksDoNothing() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        SharedPreferences store = UpdateInstaller.resultStore(app);
        int code = BuildConfig.VERSION_CODE + 1;
        store.edit().putString(UpdateInstaller.RESULT_KEY, UpdateInstaller.Result.INSTALLING.name())
                .putInt(UpdateInstaller.CODE, code)
                .putInt(UpdateInstaller.SESSION, 42).putString(UpdateInstaller.ATTEMPT, "current")
                .putBoolean(UpdateInstaller.AUTOMATIC, true).apply();
        InstallResultReceiver receiver = new InstallResultReceiver();
        Intent result = new Intent(UpdateInstaller.ACTION)
                .setData(Uri.parse("flowgym-install://result/older"))
                .putExtra(PackageInstaller.EXTRA_SESSION_ID, 42)
                .putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_SUCCESS);
        receiver.onReceive(app, result);
        assertEquals("current", store.getString(UpdateInstaller.ATTEMPT, null));
        result.setData(Uri.parse("flowgym-install://result/current"));
        result.putExtra(PackageInstaller.EXTRA_SESSION_ID, 15);
        receiver.onReceive(app, result);
        assertEquals("current", store.getString(UpdateInstaller.ATTEMPT, null));

        result.putExtra(PackageInstaller.EXTRA_SESSION_ID, 42)
                .putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
                .putExtra(Intent.EXTRA_INTENT, new Intent(Intent.ACTION_VIEW));
        receiver.onReceive(app, result);
        assertEquals(UpdateInstaller.Result.CONFIRMATION_REQUIRED, UpdateInstaller.lastResult(app));
        assertTrue(UpdateInstaller.shouldSkipAutomatic(app, code));
        assertFalse(UpdateInstaller.shouldSkipAutomatic(app, code + 1));
        assertFalse(UpdateInstaller.isInstalling(app));
        assertNull(Shadows.shadowOf(app).getNextStartedActivity());
        result.putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_ABORTED);
        receiver.onReceive(app, result);
        assertEquals(UpdateInstaller.Result.CONFIRMATION_REQUIRED, UpdateInstaller.lastResult(app));
    }
}
