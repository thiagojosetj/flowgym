package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.BuildConfig;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * Which build is on the phone (Settings).
 *
 * <p>Side-loading the same version name twice is normal while the app is being built, so the name
 * alone cannot answer "is this the build I just installed?". The version CODE can: it is also the
 * only part Android itself compares when deciding whether an APK is an upgrade.
 *
 * <p>The expected values come from {@code BuildConfig} rather than being spelled out, so bumping
 * the version does not break this test - what it protects is that both parts are shown at all.
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SettingsVersionFlowTest {

    @Test
    public void settingsNamesBothTheVersionAndTheBuildCode() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openSettings();

            onView(withId(R.id.version)).perform(scrollTo()).check(matches(allOf(isDisplayed(),
                    withText(containsString(BuildConfig.VERSION_NAME)),
                    withText(containsString(String.valueOf(BuildConfig.VERSION_CODE))))));
        }
    }

    @Test
    public void openingUpdatesAndRotatingDoesNotCheckOrEnableAnything() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSettings();
            onView(withId(R.id.open_updates)).perform(scrollTo(), click());
            for (int pass = 0; pass < 2; pass++) {
                onView(withId(R.id.update_check)).check(matches(isDisplayed()));
                onView(withId(R.id.update_version)).check(matches(withText(
                        containsString(BuildConfig.VERSION_NAME))));
                scenario.onActivity(a -> {
                    org.junit.Assert.assertNull(org.robolectric.Shadows.shadowOf(a).getNextStartedActivity());
                    org.junit.Assert.assertEquals(android.view.View.GONE, a.findViewById(R.id.update_progress).getVisibility());
                    org.junit.Assert.assertEquals(android.view.View.GONE, a.findViewById(R.id.update_install).getVisibility());
                    org.junit.Assert.assertEquals(android.view.View.GONE, a.findViewById(R.id.update_permission).getVisibility());
                    android.widget.CompoundButton auto = a.findViewById(R.id.update_automatic);
                    org.junit.Assert.assertFalse(auto.isEnabled());
                    org.junit.Assert.assertFalse(auto.isChecked());
                });
                if (pass == 0) scenario.recreate();
            }
        }
    }

    @Test
    public void onlyAnExplicitTapOpensTheOfficialDownloadWithoutAnyUserData() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSettings();
            onView(withId(R.id.update_hint)).check(matches(withText(R.string.update_debug_hint)));
            scenario.onActivity(a -> org.junit.Assert.assertNull(
                    org.robolectric.Shadows.shadowOf(a).getNextStartedActivity()));
            onView(withId(R.id.open_release)).perform(scrollTo(), click());
            scenario.onActivity(a -> {
                android.content.Intent intent = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
                org.junit.Assert.assertEquals(android.content.Intent.ACTION_VIEW, intent.getAction());
                org.junit.Assert.assertEquals(
                        "https://github.com/thiagojosetj/flowgym/releases/latest/download/FlowGym.apk",
                        intent.getDataString());
                org.junit.Assert.assertNull(intent.getExtras());
                org.junit.Assert.assertNull(intent.getClipData());
                org.junit.Assert.assertEquals(0, intent.getFlags());
            });
        }
    }

    /** The gear in the app bar: an icon-only action, so it is found by what it announces. */
    private static void openSettings() {
        onView(withContentDescription(R.string.action_settings)).perform(click());
    }
}
