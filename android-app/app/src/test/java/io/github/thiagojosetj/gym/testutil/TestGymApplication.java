package io.github.thiagojosetj.gym.testutil;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.os.Build;

import androidx.annotation.NonNull;

import org.robolectric.Shadows;

import java.util.Arrays;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.service.ActiveWorkoutService;

/**
 * Application for UI tests (use with {@code @Config(application = TestGymApplication.class)}):
 * same app, but backed by a fresh in-memory database with synchronous executors.
 *
 * <p>Its clock can be moved. It starts exactly where {@link TestContainers#FIXED_CLOCK} does, so a
 * test that never touches it sees the same fixed instant as before. A test that needs two sessions
 * to be distinguishable in time - the comparison in PRODUCT_SPEC section 11 looks for a STRICTLY
 * older session of the same workout - advances it between them. Without that, two workouts
 * performed in the same test share an instant and neither can be the other's previous.
 *
 * <p>The clock belongs to the application instance, not to a static field: Robolectric builds a
 * new one per test, so nothing carries over into the next.
 */
public class TestGymApplication extends GymApplication {

    private final MutableClock clock = new MutableClock(TestContainers.FIXED_CLOCK.instant());

    @NonNull
    @Override
    protected AppContainer createContainer() {
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.P) grantOwnReceiverPermission();
        return TestContainers.create(this, TestContainers.inMemoryDatabase(this), clock);
    }

    /**
     * The API 28 shadow does not grant the app's own signature permission on installation.
     * Reject a missing or weakened declaration before simulating that single grant.
     */
    private void grantOwnReceiverPermission() {
        String required = getPackageName() + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            if (info.requestedPermissions != null && Arrays.asList(info.requestedPermissions).contains(required)
                    && info.permissions != null) {
                for (PermissionInfo entry : info.permissions) {
                    if (required.equals(entry.name) && entry.getProtection() == PermissionInfo.PROTECTION_SIGNATURE) {
                        Shadows.shadowOf(this).grantPermissions(required);
                        return;
                    }
                }
            }
            throw new AssertionError("Expected an app-defined, requested signature permission");
        } catch (PackageManager.NameNotFoundException absent) {
            throw new AssertionError(absent);
        }
    }

    @Override
    public void onTerminate() {
        try {
            routineReminders().close();
            ActiveWorkoutService.stop(this);
            // Test containers execute writes synchronously; no queued disk write may outlive
            // the database. Activities and manually created services close in their tests.
            if (container().database.isOpen()) {
                container().database.close();
            }
        } finally {
            super.onTerminate();
        }
    }

    /** The clock the whole app runs on in this test. */
    public MutableClock clock() {
        return clock;
    }
}
