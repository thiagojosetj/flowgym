package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertNotNull;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class BodyWeightFlowTest {
    @Test
    public void twoPoundMeasurementsShowAChartAndKeepTheDraftWhenDeleting() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            app.container().settings.setWeightUnit(WeightUnit.POUND);
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_body_weight)).perform(click());
            onView(withId(R.id.weight_input)).perform(replaceText("150"));
            onView(withId(R.id.save_weight)).perform(click());
            onView(withId(R.id.weight_chart_note)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.weight_chart)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.weight_input)).perform(replaceText("160"));
            onView(withId(R.id.save_weight)).perform(click());
            onView(withId(R.id.weight_chart)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withText(containsString("150 lb"))).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.weight_input)).perform(replaceText("155"));
            onView(withContentDescription(containsString("160 lb"))).perform(scrollTo(), click());
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.weight_input)).check(matches(withText("155")));
        }
    }

    @Test
    public void zeroIsRejectedWithoutCreatingAMeasurement() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_body_weight)).perform(click());
            onView(withId(R.id.weight_input)).perform(replaceText("0"));
            onView(withId(R.id.save_weight)).perform(click());
            onView(withId(R.id.weight_field)).check((view, missing) -> {
                if (missing != null) throw missing;
                assertNotNull(((TextInputLayout) view).getError());
            });
            onView(withText(R.string.body_weight_empty)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void measurementAppearsInHistoryAndDeletionRequiresConfirmation() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_body_weight)).perform(click());
            onView(withText(R.string.body_weight_empty)).check(matches(isDisplayed()));
            onView(withId(R.id.weight_input)).perform(replaceText("72,5"));
            onView(withId(R.id.save_weight)).perform(click());
            onView(withText(containsString("72,5 kg"))).check(matches(isDisplayed()));
            onView(withId(R.id.delete_weight)).perform(scrollTo(), click());
            onView(withText(R.string.body_weight_delete_title)).inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.body_weight_empty)).check(matches(isDisplayed()));
        }
    }
}
