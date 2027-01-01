package io.github.thiagojosetj.gym.update;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.job.JobInfo;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, sdk = 31)
public class UpdatePreferencesTest {
    @Test public void debugNeverEnablesAutomaticUpdates() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("automatic_updates", 0).edit().putString("consent", "old").commit();
        assertFalse(UpdatePreferences.isAutomatic(app));
        assertFalse(UpdatePreferences.setAutomatic(app, true));
        UpdatePreferences.reconcile(app);
        assertFalse(UpdatePreferences.allowed(app, "old"));
    }

    @Test public void scheduleRequiresUnmeteredNetworkAndHealthyBattery() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        JobInfo job = UpdatePreferences.jobInfo(app);
        assertTrue(job.isPeriodic());
        assertTrue(job.isPersisted());
        assertTrue(job.isRequireBatteryNotLow());
        assertTrue(job.getRequiredNetwork().hasCapability(
                android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
    }
}
