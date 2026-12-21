package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class InterfaceSizeTest {
    @Test public void preferenceDefaultsAndSurvivesNewReader() {
        Context context = ApplicationProvider.getApplicationContext();
        SharedPreferences storage = context.getSharedPreferences("interface_size_test", Context.MODE_PRIVATE);
        storage.edit().clear().commit();
        UiPreferences preferences = new UiPreferences(storage);
        assertEquals(UiPreferences.InterfaceSize.STANDARD, preferences.interfaceSize());
        preferences.setInterfaceSize(UiPreferences.InterfaceSize.COMPACT);
        assertEquals(UiPreferences.InterfaceSize.COMPACT, new UiPreferences(storage).interfaceSize());
        storage.edit().clear().commit();
    }

    @Test public void changingSizeKeepsSettingsOpenAfterRecreation() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.size_large)).perform(scrollTo(), click());
            onView(withId(R.id.size_large)).check(matches(isChecked()));
            scenario.recreate();
            onView(withId(R.id.size_large)).check(matches(isChecked()));
            onView(withId(R.id.size_standard)).perform(scrollTo(), click());
            onView(withId(R.id.size_standard)).check(matches(isChecked()));
        }
    }

    @Test public void eachSizeAppliesItsMarginAndKeepsTouchTargetsAtLeast48Dp() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            int[] sizes = {R.id.size_compact, R.id.size_standard, R.id.size_large};
            int[] margins = {12, 16, 20};
            try {
                for (int i = 0; i < sizes.length; i++) {
                    onView(withId(sizes[i])).perform(scrollTo(), click());
                    scenario.recreate();
                    onView(withId(sizes[i])).check(matches(isChecked()));
                    int expectedDp = margins[i];
                    onView(withId(R.id.theme_title)).check((view, error) -> {
                        if (error != null) throw error;
                        View container = (View) view.getParent();
                        float density = view.getResources().getDisplayMetrics().density;
                        assertEquals(Math.round(expectedDp * density), container.getPaddingLeft());
                        assertEquals(Math.round(expectedDp * density), container.getPaddingTop());
                    });
                    for (int button : new int[]{R.id.size_compact, R.id.size_standard, R.id.size_large}) {
                        onView(withId(button)).perform(scrollTo()).check((view, error) -> {
                            if (error != null) throw error;
                            float density = view.getResources().getDisplayMetrics().density;
                            assertTrue(view.getHeight() >= Math.round(48 * density));
                        });
                    }
                }
            } finally {
                scenario.onActivity(activity -> ((GymApplication) activity.getApplication())
                        .container().uiPreferences.setInterfaceSize(UiPreferences.InterfaceSize.STANDARD));
            }
        }
    }
}
