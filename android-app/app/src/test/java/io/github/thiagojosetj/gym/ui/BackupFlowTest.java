package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.WindowManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class BackupFlowTest {
    @Test public void pickerAndPasswordCanBeCancelled() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.open_backup)).perform(scrollTo(), click());
            onView(withId(R.id.backup_export)).perform(click());
            scenario.onActivity(activity -> {
                Intent intent = shadowOf(activity).getNextStartedActivity();
                assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.getAction());
                assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false));
                shadowOf(activity).receiveResult(intent, Activity.RESULT_CANCELED, null);
            });
            onView(withId(R.id.backup_restore)).perform(click());
            scenario.onActivity(activity -> {
                Intent intent = shadowOf(activity).getNextStartedActivity();
                assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.getAction());
                shadowOf(activity).receiveResult(intent, Activity.RESULT_OK,
                        new Intent().setData(Uri.parse("content://test/backup")));
            });
            onView(withText(R.string.backup_confirm)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.backup_export)).perform(click());
            scenario.onActivity(activity -> {
                Intent intent = shadowOf(activity).getNextStartedActivity();
                shadowOf(activity).receiveResult(intent, Activity.RESULT_OK,
                        new Intent().setData(Uri.parse("content://test/backup")));
            });
            onView(withId(R.id.password_input)).inRoot(isDialog()).perform(replaceText("test password"));
            scenario.onActivity(activity -> assertTrue((activity.getWindow().getAttributes().flags
                    & WindowManager.LayoutParams.FLAG_SECURE) != 0));
            onView(withText(android.R.string.ok)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.backup_password_error)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.backup_cancelled)).check(matches(isDisplayed()));
            scenario.onActivity(activity -> assertEquals(0, activity.getWindow().getAttributes().flags
                    & WindowManager.LayoutParams.FLAG_SECURE));
        }
    }
}
