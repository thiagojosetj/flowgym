package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isNotChecked;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withParentIndex;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.database.Cursor;
import android.os.Looper;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.Objects;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * Configurable prefill from the previous session (PRODUCT_SPEC ACT-03, §4.3 & §16).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class PrefillSettingFlowTest {

    private static final String BENCH = "Supino reto com barra";

    @Test
    public void prefillSwitchDefaultsToOnAndPersistsAcrossRecreation() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSettings();
            onView(withId(R.id.switch_prefill_previous)).perform(scrollTo()).check(matches(isChecked()));
            onView(withId(R.id.switch_prefill_previous)).perform(scrollTo(), click());

            scenario.recreate();

            onView(withId(R.id.switch_prefill_previous)).perform(scrollTo()).check(matches(isNotChecked()));
        }
    }

    @Test
    public void prefillOnSuggestsPreviousWithoutConfirmingAndOffNeverInventsARange() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            createRangedTemplate("Push Ranged", "8-10", null);

            // Session 1: log 40 kg x 10 reps on set 1 and finish.
            startWorkout();
            onView(setRow(0, R.id.weight_input)).perform(replaceText("40"));
            onView(setRow(0, R.id.reps_input)).perform(replaceText("10"));
            onView(setRow(0, R.id.button_done)).perform(click());
            finishAndCloseSummary();

            ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                    .advance(Duration.ofDays(2));

            // Session 2 with prefill ON (default): suggests 40 and 10 as placeholders, inputs stay empty.
            startWorkout();
            onView(setRow(0, R.id.previous)).check(matches(withText(containsString("10 reps · 40 kg"))));
            onView(setRow(0, R.id.weight_input)).check(matches(withText("")));
            onView(setRow(0, R.id.reps_input)).check(matches(withText("")));
            onView(setRow(0, R.id.weight_layout)).check(matches(hasPlaceholder("40")));
            onView(setRow(0, R.id.reps_layout)).check(matches(hasPlaceholder("10")));

            // Confirming set 1 adopts the suggested 40 kg x 10 reps.
            onView(setRow(0, R.id.button_done)).perform(click());
            assertEquals(40_000L, latestSetLong("weight_g").longValue());
            assertEquals(10L, latestSetLong("reps").longValue());
            finishAndCloseSummary();

            // Turn prefill OFF in Settings.
            onView(withId(R.id.homeFragment)).perform(click());
            openSettings();
            onView(withId(R.id.switch_prefill_previous)).perform(scrollTo(), click());
            AppSettings current = LiveDataTestUtil.getOrAwaitValue(appContainer().settings.observeSettings());
            assertEquals(false, current.prefillFromPrevious());
            pressBack();

            ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                    .advance(Duration.ofDays(2));

            // Session 3 with prefill OFF: "Anterior" still shows for reference, but placeholders are empty
            // (and range 8-10 does NOT invent 8).
            startWorkout();
            onView(setRow(0, R.id.previous)).check(matches(withText(containsString("10 reps · 40 kg"))));
            onView(setRow(0, R.id.weight_layout)).check(matches(hasPlaceholder(null)));
            onView(setRow(0, R.id.reps_layout)).check(matches(hasPlaceholder(null)));

            // Confirming without typing records NULL weight and NULL reps (never invents 8 or adopts 40/10).
            onView(setRow(0, R.id.button_done)).perform(click());
            assertNull(latestSetLong("weight_g"));
            assertNull(latestSetLong("reps"));
        }
    }

    @Test
    public void prefillOffStillSuggestsFixedPlanInsteadOfPreviousSession() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            createRangedTemplate("Push Fixed", "12", "30");

            // Session 1 performs 40 kg x 10 (different from fixed plan 30 kg x 12).
            startWorkout();
            onView(setRow(0, R.id.weight_input)).perform(replaceText("40"));
            onView(setRow(0, R.id.reps_input)).perform(replaceText("10"));
            onView(setRow(0, R.id.button_done)).perform(click());
            finishAndCloseSummary();

            // Disable prefill from previous session.
            onView(withId(R.id.homeFragment)).perform(click());
            openSettings();
            onView(withId(R.id.switch_prefill_previous)).perform(scrollTo(), click());
            AppSettings current = LiveDataTestUtil.getOrAwaitValue(appContainer().settings.observeSettings());
            assertEquals(false, current.prefillFromPrevious());
            pressBack();

            ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                    .advance(Duration.ofDays(2));

            startWorkout();
            onView(setRow(0, R.id.previous)).check(matches(withText(containsString("10 reps · 40 kg"))));
            // Suggestions come from the fixed plan (30 kg, 12 reps), NOT from previous (40 kg, 10 reps).
            onView(setRow(0, R.id.weight_layout)).check(matches(hasPlaceholder("30")));
            onView(setRow(0, R.id.reps_layout)).check(matches(hasPlaceholder("12")));
            onView(setRow(0, R.id.button_done)).perform(click());
            assertEquals(30_000L, latestSetLong("weight_g").longValue());
            assertEquals(12L, latestSetLong("reps").longValue());
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void createRangedTemplate(String name, String repsExpr, @Nullable String weightExpr) {
        onView(withId(R.id.templateListFragment)).perform(click());
        onView(withId(R.id.fab_new)).perform(click());
        onView(withId(R.id.name_input)).perform(replaceText(name));
        onView(withId(R.id.button_add)).perform(click());
        onView(withId(R.id.search_input)).perform(replaceText("supino reto"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        onView(withText(BENCH)).perform(click());
        onView(withText("Adicionar 1 exercício")).perform(click());

        onView(withText("3 séries × 12 reps")).perform(click());
        onView(planRow(0, R.id.reps_input)).inRoot(isDialog()).perform(replaceText(repsExpr));
        if (weightExpr != null) {
            onView(planRow(0, R.id.weight_input)).inRoot(isDialog()).perform(replaceText(weightExpr));
        }
        onView(withId(R.id.button_copy_first)).inRoot(isDialog()).perform(click());
        onView(withId(R.id.button_apply)).inRoot(isDialog()).perform(scrollTo(), click());
        onView(withId(R.id.action_save)).perform(click());
    }

    private static void startWorkout() {
        onView(withId(R.id.templateListFragment)).perform(click());
        onView(withId(R.id.button_more)).perform(click());
        onView(withText(R.string.session_start)).perform(click());
    }

    private static void finishAndCloseSummary() {
        onView(withId(R.id.button_finish)).perform(click());
        onView(withText(R.string.finish_confirm)).inRoot(isDialog()).perform(click());
        onView(withText(R.string.summary_close)).inRoot(isDialog()).perform(click());
    }

    private static void openSettings() {
        onView(withContentDescription(R.string.action_settings)).perform(click());
    }

    private static AppContainer appContainer() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }

    @Nullable
    private static Long latestSetLong(String column) {
        try (Cursor c = appContainer().database.getOpenHelper().getReadableDatabase().query(
                "SELECT " + column + " FROM set_log WHERE status = 'COMPLETED'"
                        + " ORDER BY completed_at DESC LIMIT 1")) {
            assertTrue(c.moveToFirst());
            return c.isNull(0) ? null : c.getLong(0);
        }
    }

    private static Matcher<View> planRow(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.sets_container)), withParentIndex(index))));
    }

    private static Matcher<View> setRow(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.list)), withParentIndex(index + 1))));
    }

    private static Matcher<View> hasPlaceholder(@Nullable String expected) {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(View item) {
                if (!(item instanceof TextInputLayout til)) {
                    return false;
                }
                CharSequence actual = til.getPlaceholderText();
                String actualStr = actual == null || actual.length() == 0 ? null : actual.toString();
                return Objects.equals(expected, actualStr);
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("TextInputLayout with placeholderText ").appendValue(expected);
            }
        };
    }
}
