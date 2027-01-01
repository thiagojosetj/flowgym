package io.github.thiagojosetj.gym.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.io.IOException;

import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.update.UpdateInstaller.Result;

/** Simulate a fresh process with only durable preferences and Android's session list. */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, sdk = 35)
public class UpdateRecoveryTest {
    private static final int NEXT = BuildConfig.VERSION_CODE + 1;
    private Context app;
    private SharedPreferences store;
    private PackageInstaller installer;

    @Before public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        store = UpdateInstaller.resultStore(app);
        installer = app.getPackageManager().getPackageInstaller();
    }

    @Test public void processKilledBeforeSessionCreationCanRetryEvenAfterAnOlderSuccess() {
        assertFalse(UpdateInstaller.shouldSkipAutomatic(app, NEXT));
        store.edit().putString(UpdateInstaller.RESULT_KEY, Result.INSTALLED.name())
                .putInt(UpdateInstaller.CODE, BuildConfig.VERSION_CODE).apply();
        assertFalse(UpdateInstaller.shouldSkipAutomatic(app, NEXT));
    }

    @Test public void activeButUnsubmittedCopyIsAbandonedAfterProcessDeath() throws IOException {
        int id = createSession();
        assertNotNull(installer.getSessionInfo(id));
        assertFalse(UpdateInstaller.shouldSkipAutomatic(app, NEXT));
        assertNull(installer.getSessionInfo(id));
        assertEquals(Result.FAILED, UpdateInstaller.lastResult(app));
        assertFalse(UpdateInstaller.isInstalling(app));
    }

    @Test public void submittedSessionSurvivesRestartAndAnExpiredOneAllowsRetry() throws IOException {
        int id = createSession();
        // Robolectric's installer does not perform Android's seal transition on commit.
        ReflectionHelpers.setField(installer.getSessionInfo(id), "sealed", true);
        assertTrue(UpdateInstaller.shouldSkipAutomatic(app, NEXT));
        assertTrue(UpdateInstaller.isInstalling(app));
        assertNotNull(installer.getSessionInfo(id));
        installer.abandonSession(id);
        assertFalse(UpdateInstaller.shouldSkipAutomatic(app, NEXT));
        assertFalse(UpdateInstaller.isInstalling(app));
    }

    @Test public void brokenStateAndAnAlreadyReplacedAppCannotBlockTheNextVersion() {
        store.edit().putString(UpdateInstaller.RESULT_KEY, "invalid")
                .putInt(UpdateInstaller.CODE, NEXT).apply();
        assertEquals(Result.FAILED, UpdateInstaller.lastResult(app));
        assertFalse(UpdateInstaller.shouldSkipAutomatic(app, NEXT));
        store.edit().putString(UpdateInstaller.RESULT_KEY, Result.INSTALLING.name())
                .putString(UpdateInstaller.SESSION, "invalid").apply();
        assertEquals(Result.FAILED, UpdateInstaller.lastResult(app));
        store.edit().putInt(UpdateInstaller.CODE, BuildConfig.VERSION_CODE).apply();
        assertEquals(Result.INSTALLED, UpdateInstaller.lastResult(app));
        assertFalse(UpdateInstaller.shouldSkipAutomatic(app, NEXT));
    }

    private int createSession() throws IOException {
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ApkChecks.PACKAGE);
        int id = installer.createSession(params);
        store.edit().putInt(UpdateInstaller.CODE, NEXT).putInt(UpdateInstaller.SESSION, id)
                .putString(UpdateInstaller.RESULT_KEY, Result.INSTALLING.name())
                .putString(UpdateInstaller.ATTEMPT, "interrupted")
                .putBoolean(UpdateInstaller.AUTOMATIC, true).apply();
        return id;
    }
}
