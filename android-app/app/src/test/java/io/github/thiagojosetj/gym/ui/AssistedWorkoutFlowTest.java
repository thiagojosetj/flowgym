package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withParentIndex;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static io.github.thiagojosetj.gym.ui.ActiveWorkoutFlowTest.setRow;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.database.Cursor;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/** Assistance subtracts from body weight. Losing the sign turns support into added load (§6.4). */
@RunWith(AndroidJUnit4.class)
@Config(sdk = {28, Config.TARGET_SDK}, application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class AssistedWorkoutFlowTest {

    @Test
    public void acceptingTheDisplayedAssistanceKeepsItsSignInTheNextWorkout() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            startAssistedPullUps();
            checkAssistance(setRow(0, R.id.planned), "25");
            onView(setRow(0, R.id.weight_layout)).check((view, error) -> {
                if (error != null) throw error;
                assertAssistance(((TextInputLayout) view).getPlaceholderText(), "25");
            });
            // A check tap in touch mode need not take focus from an empty input.
            onView(setRow(0, R.id.weight_input)).perform(click());
            onView(setRow(0, R.id.button_done)).perform(click());
            assertRecordedWeights(-25_000);
            checkAssistance(setRow(0, R.id.weight_input), "25");
            finish();
            app().clock().advance(Duration.ofDays(2));
            start();
            checkAssistance(setRow(0, R.id.previous), "25");
        }
    }

    @Test
    public void finishingIncludesEditedAssistanceAndKeepsItsFractionalValue() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            startAssistedPullUps();
            onView(setRow(0, R.id.weight_input)).perform(replaceText("-20,5"));
            onView(setRow(0, R.id.reps_input)).perform(replaceText("8"));
            onView(withId(R.id.button_finish)).perform(click());
            String ready = app().getResources().getQuantityString(R.plurals.finish_will_complete, 1, 1);
            onView(withText(containsString(ready))).inRoot(isDialog()).check(matches(isDisplayed()));
            confirmFinish();
            assertRecordedWeights(-20_500);
        }
    }

    @Test
    public void aDropHasItsOwnAssistanceIndependentOfTheParentSet() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            startAssistedPullUps();
            onView(setRow(0, R.id.button_add_segment)).perform(click());
            onView(withId(R.id.segment_weight_input)).perform(replaceText("-30"));
            onView(withId(R.id.segment_reps_input)).perform(replaceText("6"));
            onView(withId(R.id.segment_button_done)).perform(click());
            checkAssistance(withId(R.id.segment_weight_input), "30");
            onView(setRow(0, R.id.button_done)).perform(click());
            finish();
            assertRecordedWeights(-25_000, -30_000);
        }
    }

    @Test
    public void aKeyboardWithoutMinusCanChangeTheSignInPoundsWithoutAcceptingThePlan() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            app().container().settings.setWeightUnit(WeightUnit.POUND);
            startAssistedPullUps();
            onView(setRow(0, R.id.button_flip_load)).check(matches(not(isEnabled())));
            onView(setRow(0, R.id.weight_input)).perform(replaceText("20,5"));
            onView(setRow(0, R.id.button_flip_load)).perform(click());
            checkAssistance(setRow(0, R.id.weight_input), "20,5");
            onView(setRow(0, R.id.button_flip_load)).perform(click());
            onView(setRow(0, R.id.weight_input)).check(matches(withText("20,5")));
            onView(setRow(0, R.id.button_flip_load)).perform(click());
            onView(setRow(0, R.id.reps_input)).perform(replaceText("8"));
            scenario.recreate();
            checkAssistance(setRow(0, R.id.weight_input), "20,5");
            finish();
            assertRecordedWeights(-9_299); // 20.5 lb, rounded once to the nearest gram
        }
    }

    @Test
    public void anEmptyFieldDoesNotAdoptThePlanOnFinishAndAnExplicitZeroStaysZero() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            startAssistedPullUps();
            onView(setRow(0, R.id.weight_input)).perform(replaceText("-5"), replaceText(""));
            onView(setRow(0, R.id.reps_input)).perform(replaceText("7"));
            onView(setRow(1, R.id.weight_input)).perform(replaceText("0"));
            onView(setRow(1, R.id.reps_input)).perform(replaceText("9"));
            finish();
            try (Cursor cursor = app().container().database.getOpenHelper().getReadableDatabase()
                    .query("SELECT weight_g FROM set_log WHERE status='COMPLETED' ORDER BY position")) {
                assertEquals(2, cursor.getCount());
                assertTrue(cursor.moveToFirst());
                assertTrue(cursor.isNull(0));
                assertTrue(cursor.moveToNext());
                assertFalse(cursor.isNull(0));
                assertEquals(0, cursor.getLong(0));
            }
        }
    }

    @Test
    public void aSignAloneCannotBeFlippedIntoAnEmptyFieldOrSilentlyAdoptThePlan() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            startAssistedPullUps();
            for (String sign : new String[]{"-", "+", "−"}) {
                onView(setRow(0, R.id.weight_input)).perform(replaceText(sign));
                onView(setRow(0, R.id.button_flip_load)).check(matches(not(isEnabled())));
                onView(setRow(0, R.id.button_done)).perform(click());
                onView(setRow(0, R.id.weight_input)).check(matches(withText(sign)));
                assertRecordedWeights();
            }
        }
    }

    @Test
    public void aBarbellNeverRecordsAssistance() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            createExercise("supino reto", "Supino reto com barra");
            onView(withId(R.id.action_save)).perform(click());
            start();
            onView(setRow(0, R.id.weight_input)).perform(replaceText("-20"));
            onView(setRow(0, R.id.reps_input)).perform(replaceText("8"));
            onView(setRow(0, R.id.button_done)).perform(click());
            try (Cursor cursor = app().container().database.getOpenHelper().getReadableDatabase()
                    .query("SELECT weight_g FROM set_log WHERE weight_g IS NOT NULL OR status='COMPLETED'")) {
                assertEquals(0, cursor.getCount());
            }
        }
    }

    private static void startAssistedPullUps() {
        createExercise("barra fixa", "Barra fixa (pegada pronada)");
        onView(withText(containsString("3 séries × 12 reps"))).perform(click());
        onView(allOf(withId(R.id.weight_input), isDescendantOfA(
                allOf(withParent(withId(R.id.sets_container)), withParentIndex(0)))))
                .inRoot(isDialog()).perform(replaceText("25"));
        onView(withId(R.id.button_assisted)).inRoot(isDialog()).perform(scrollTo(), click());
        onView(withId(R.id.button_apply)).inRoot(isDialog()).perform(scrollTo(), click());
        onView(withId(R.id.action_save)).perform(click());
        start();
    }

    private static void createExercise(String search, String name) {
        onView(withId(R.id.templateListFragment)).perform(click());
        onView(withId(R.id.fab_new)).perform(click());
        onView(withId(R.id.name_input)).perform(replaceText("Treino A"));
        onView(withId(R.id.button_add)).perform(click());
        onView(withId(R.id.search_input)).perform(replaceText(search));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        onView(withText(name)).perform(click());
        onView(withText("Adicionar 1 exercício")).perform(click());
    }

    private static void start() {
        onView(withId(R.id.templateListFragment)).perform(click());
        onView(withId(R.id.button_more)).perform(click());
        onView(withText(R.string.session_start)).perform(click());
    }

    private static void finish() {
        onView(withId(R.id.button_finish)).perform(click());
        confirmFinish();
    }

    private static void confirmFinish() {
        onView(withText(R.string.finish_confirm)).inRoot(isDialog()).perform(click());
        onView(withText(R.string.summary_close)).inRoot(isDialog()).perform(click());
    }

    private static void checkAssistance(Matcher<View> target, String amount) {
        onView(target).check((view, error) -> {
            if (error != null) throw error;
            assertAssistance(((TextView) view).getText(), amount);
        });
    }

    private static void assertAssistance(CharSequence text, String amount) {
        String normalized = String.valueOf(text).replace('−', '-').replace(" ", "");
        assertTrue("Expected assistance of " + amount + " in " + text, normalized.contains("-" + amount));
    }

    private static void assertRecordedWeights(long... grams) {
        try (Cursor cursor = app().container().database.getOpenHelper().getReadableDatabase().query(
                "SELECT weight_g FROM set_log WHERE status = 'COMPLETED' ORDER BY parent_set_id IS NOT NULL")) {
            assertEquals(grams.length, cursor.getCount());
            for (long expected : grams) {
                assertTrue(cursor.moveToNext());
                assertEquals(expected, cursor.getLong(0));
            }
        }
    }

    private static TestGymApplication app() {
        return ApplicationProvider.getApplicationContext();
    }
}
