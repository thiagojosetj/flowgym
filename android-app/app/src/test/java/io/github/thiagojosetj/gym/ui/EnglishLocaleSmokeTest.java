package io.github.thiagojosetj.gym.ui;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "en-rUS-w411dp-h891dp")
public class EnglishLocaleSmokeTest {

    @Test
    public void rendersAllMainTabsAndSettingsInEnglishWithoutFormattingErrors() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withText("Ready to train?")).check(matches(isDisplayed()));

            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.empty_title)).check(matches(withText("No workouts yet")));

            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            onView(withId(R.id.search_input)).check(matches(isDisplayed()));

            onView(withId(R.id.historyListFragment)).perform(click());
            onView(withText("No workouts in history")).check(matches(isDisplayed()));

            onView(withId(R.id.progressFragment)).perform(click());
            onView(withText("Nothing to measure yet")).check(matches(isDisplayed()));

            onView(withId(R.id.homeFragment)).perform(click());
            onView(withContentDescription("Settings")).perform(click());
            onView(withId(R.id.data_section_title)).perform(scrollTo())
                    .check(matches(withText("Your data")));
            onView(withId(R.id.btn_export_json)).perform(scrollTo())
                    .check(matches(withText("Export full backup (JSON)")));
        }
    }
}
