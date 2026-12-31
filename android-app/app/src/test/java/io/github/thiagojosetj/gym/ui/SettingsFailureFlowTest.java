package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isNotChecked;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import android.widget.EditText;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SettingsFailureFlowTest {
    @Test public void stoppedScreenRestoresBothFieldsButKeepsANewerInvalidDraft() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.rest_input)).perform(scrollTo(), click());
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "CREATE TRIGGER reject_both BEFORE INSERT ON user_setting "
                    + "BEGIN SELECT RAISE(FAIL, 'test'); END");
            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.onActivity(activity -> {
                EditText rest = activity.findViewById(R.id.rest_input);
                rest.requestFocus();
                rest.setText("9");
                activity.findViewById(R.id.unit_lb).performClick();
            });
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withId(R.id.rest_input)).check(matches(withText("90")));
            onView(withId(R.id.unit_kg)).check(matches(isChecked()));

            scenario.moveToState(Lifecycle.State.CREATED);
            scenario.onActivity(activity -> {
                EditText rest = activity.findViewById(R.id.rest_input);
                rest.requestFocus();
                rest.setText("9");
                rest.setText("9999");
            });
            scenario.moveToState(Lifecycle.State.RESUMED);
            onView(withId(R.id.rest_input)).check(matches(withText("9999")));
        }
    }

    @Test public void failedUnitAndSwitchWritesRestoreTheirControlsAndShowFeedback() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_settings BEFORE INSERT ON user_setting "
                + "BEGIN SELECT RAISE(FAIL, 'private-marker'); END");
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.unit_lb)).perform(scrollTo(), click());
            onView(withId(R.id.unit_kg)).check(matches(isChecked()));
            onView(withId(R.id.unit_lb)).check(matches(isNotChecked()));
            onView(withText(R.string.settings_save_failed)).check(matches(isDisplayed()));
            onView(withId(R.id.switch_sound)).perform(scrollTo(), click()).check(matches(isChecked()));
            onView(withId(R.id.switch_prefill_previous)).perform(scrollTo(), click()).check(matches(isChecked()));
        }
    }
}
