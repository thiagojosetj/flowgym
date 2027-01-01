package io.github.thiagojosetj.gym.update;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.security.NetworkSecurityPolicy;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.ui.MainActivity;

/** Inspect the installed debug APK on the API 35 emulator. Never check, download or install. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 35)
public class UpdatePolicyDeviceTest {
    @Test public void installedUpdateEndpointsArePrivateAndCleartextIsDenied() throws Exception {
        Context app = ApplicationProvider.getApplicationContext();
        assertTrue((app.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0);
        PackageManager manager = app.getPackageManager();
        ServiceInfo service = manager.getServiceInfo(new ComponentName(app, UpdateJobService.class),
                PackageManager.ComponentInfoFlags.of(0));
        assertFalse(service.exported);
        assertEquals(JobService.PERMISSION_BIND, service.permission);
        ActivityInfo receiver = manager.getReceiverInfo(new ComponentName(app, InstallResultReceiver.class),
                PackageManager.ComponentInfoFlags.of(0));
        assertFalse(receiver.exported);
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted());
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("github.com"));

        String[] permissions = manager.getPackageInfo(app.getPackageName(),
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS)).requestedPermissions;
        assertNotNull(permissions);
        List<String> declared = Arrays.asList(permissions);
        assertTrue(declared.contains(Manifest.permission.INTERNET));
        assertTrue(declared.contains(Manifest.permission.ACCESS_NETWORK_STATE));
        assertTrue(declared.contains(Manifest.permission.RECEIVE_BOOT_COMPLETED));
        assertTrue(declared.contains(Manifest.permission.REQUEST_INSTALL_PACKAGES));
        assertTrue(declared.contains(Manifest.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION));
    }

    @Test public void openingSettingsLeavesAutomaticUpdatesOffAndUnscheduledInDebug() {
        Context app = ApplicationProvider.getApplicationContext();
        JobScheduler jobs = app.getSystemService(JobScheduler.class);
        assertNotNull(jobs);
        assertFalse(UpdatePreferences.isAutomatic(app));
        assertNull(jobs.getPendingJob(UpdatePreferences.JOB_ID));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.open_updates)).perform(scrollTo(), click());
            onView(withId(R.id.update_check)).check(matches(isDisplayed()));
            onView(withId(R.id.update_automatic)).check(matches(not(isEnabled())));
            onView(withId(R.id.update_automatic)).check(matches(not(isChecked())));
            assertFalse(UpdatePreferences.isAutomatic(app));
            assertNull(jobs.getPendingJob(UpdatePreferences.JOB_ID));
        }
    }
}
