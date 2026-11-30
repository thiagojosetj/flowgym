package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.ViewGroup;

import androidx.fragment.app.Fragment;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.time.LocalDate;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.body.BodyWeightHistory;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.ui.progress.BodyWeightFragment;

/**
 * Body weight tracking and chart (PRODUCT_SPEC PRG-05).
 *
 * <p>The test clock stands on Monday 21 September 2026.
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class BodyWeightFlowTest {

    @Test
    public void opensFromProgressToolbarAndShowsHonestEmptyState() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();

            onView(withText(R.string.body_weight_empty_title)).check(matches(isDisplayed()));
            onView(withId(R.id.summary_card)).check(matches(not(isDisplayed())));
        }
    }

    @Test
    public void firstMeasurementIsBaselineWithoutDeltaOrTrendLine() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();

            onView(withId(R.id.button_record_first)).perform(click());
            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("80.5"));
            onView(withId(R.id.notes_input)).inRoot(isDialog()).perform(replaceText("  em jejum  "));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.latest_weight)).check(matches(withText("80,5 kg")));
            onView(withId(R.id.latest_date)).check(matches(withText("21 de set. de 2026")));
            // First measurement is a baseline, never "+80,5 kg from 0".
            onView(withId(R.id.latest_delta)).check(matches(withText(R.string.body_weight_baseline)));
            // A single point cannot draw a trend line.
            onView(withId(R.id.chart_card)).check(matches(not(isDisplayed())));
            onView(withId(R.id.chart_note))
                    .check(matches(withText(R.string.body_weight_chart_needs_two)));
            onView(withText("em jejum")).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
        }
    }

    @Test
    public void secondMeasurementShowsDeltaDrawsChartAndUpdatesSpokenSummary() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            recordInDb(80_500L, LocalDate.of(2026, 9, 21), null);
            advanceDays(2);
            openBodyWeight();

            onView(withId(R.id.fab_add_weight)).perform(click());
            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("79.8"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.latest_weight)).check(matches(withText("79,8 kg")));
            onView(withId(R.id.latest_delta))
                    .check(matches(withText("↓ −0,7 kg desde 21 de set. de 2026")));
            onView(withId(R.id.chart_card)).check(matches(isDisplayed()));
            onView(withId(R.id.chart_reading)).check(matches(withText("23 set. · 79,8 kg")));
            onView(withId(R.id.chart)).check(matches(withContentDescription(allOf(
                    containsString("2 registros"),
                    containsString("79,8 kg"),
                    containsString("80,5 kg")))));

            // Equal measurement reports unchanged neutrally.
            advanceDays(1);
            onView(withId(R.id.fab_add_weight)).perform(click());
            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("79.8"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.latest_delta))
                    .check(matches(withText("= Sem variação desde 23 de set. de 2026")));

            // Higher measurement reports upward arrow neutrally.
            advanceDays(1);
            onView(withId(R.id.fab_add_weight)).perform(click());
            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("80.4"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.latest_delta))
                    .check(matches(withText("↑ +0,6 kg desde 24 de set. de 2026")));
        }
    }

    @Test
    public void editsAndDeletesEntryThroughRowMenuWithConfirmation() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            recordInDb(80_000L, LocalDate.of(2026, 9, 21), "com roupa");
            openBodyWeight();

            onView(withText("com roupa")).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));

            onView(withContentDescription("Mais opções para registro de 21 de set. de 2026"))
                    .perform(scrollTo(), click());
            onView(withText(R.string.body_weight_action_edit)).perform(click());
            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("79.2"));
            onView(withId(R.id.notes_input)).inRoot(isDialog()).perform(replaceText("   "));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.latest_weight)).check(matches(withText("79,2 kg")));
            onView(withId(R.id.entry_notes)).check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withContentDescription("Mais opções para registro de 21 de set. de 2026"))
                    .perform(scrollTo(), click());
            onView(withText(R.string.body_weight_action_delete)).perform(click());
            onView(withText(containsString("79,2 kg"))).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());

            onView(withText(R.string.body_weight_empty_title)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void windowFilterNarrowsChartAndListDisablesUselessOptionsAndAnnouncesCount() {
        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            for (int i = 0; i < 6; i++) {
                recordInDb(82_000L - (i * 500L), LocalDate.of(2026, 9, 10 + i), null);
                advanceDays(1);
            }
            openBodyWeight();

            onView(withId(R.id.window_5)).check(matches(isEnabled()));
            onView(withId(R.id.window_10)).check(matches(not(isEnabled())));
            onView(withId(R.id.window_30)).check(matches(not(isEnabled())));
            onView(withId(R.id.window_all)).check(matches(isChecked()));
            onView(withId(R.id.window_note)).check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withId(R.id.window_5)).perform(scrollTo(), click());

            onView(withId(R.id.window_5)).check(matches(isChecked()));
            onView(withId(R.id.window_note))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.window_note))
                    .check(matches(withText("Mostrando os últimos 5 de 6 registros.")));
            onView(withId(R.id.summary_scope_note))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            assertEquals(5, entryRowCount(scenario));
            // Chart reading begins on newest entry, latest summary remains outside window.
            onView(withId(R.id.latest_weight)).check(matches(withText("79,5 kg")));
        }
    }

    @Test
    public void respectsPoundWeightUnitForInputDisplayAndChart() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            container().settings.setWeightUnit(WeightUnit.POUND);
            recordInDb(WeightUnit.POUND.toGrams(185.0), LocalDate.of(2026, 9, 19), null);
            advanceDays(2);
            openBodyWeight();

            onView(withId(R.id.fab_add_weight)).perform(click());
            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("180"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.latest_weight)).check(matches(withText("180 lb")));
            onView(withId(R.id.latest_delta))
                    .check(matches(withText("↓ −5 lb desde 19 de set. de 2026")));
            onView(withId(R.id.chart_caption)).check(matches(withText("Peso corporal (lb)")));
            onView(withId(R.id.chart_reading)).check(matches(withText("23 set. · 180 lb")));

            BodyWeightHistory stored = LiveDataTestUtil.getOrAwaitValue(
                    container().bodyMeasurements.observeBodyWeightHistory());
            assertEquals(WeightUnit.POUND.toGrams(180.0), stored.latest().weightGrams());
        }
    }

    @Test
    public void datePickerConvertsUtcMillisWithoutTimezoneShift() {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();

            onView(withId(R.id.button_record_first)).perform(click());
            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("80"));
            // Open MaterialDatePicker and confirm its default selection (today = 21 Sep 2026 UTC).
            // Without PickedDays.of(...) (UTC -> LocalDate), Sao Paulo (UTC-3) would read it as 20 Sep.
            onView(withId(R.id.button_date)).inRoot(isDialog()).perform(click());
            onView(withId(com.google.android.material.R.id.confirm_button))
                    .inRoot(isDialog()).perform(click());
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.latest_date)).check(matches(withText("21 de set. de 2026")));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void sheetRejectsMissingInvalidAndOutOfRangeWeightsWithoutDismissing() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();
            onView(withId(R.id.button_record_first)).perform(click());

            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.body_weight_error_weight_required))
                    .inRoot(isDialog()).check(matches(isDisplayed()));

            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("abc"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.body_weight_error_weight_invalid))
                    .inRoot(isDialog()).check(matches(isDisplayed()));

            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("19"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());
            onView(withText("Informe um peso entre 20 kg e 500 kg."))
                    .inRoot(isDialog()).check(matches(isDisplayed()));

            onView(withId(R.id.weight_input)).inRoot(isDialog()).perform(replaceText("501"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(click());
            onView(withText("Informe um peso entre 20 kg e 500 kg."))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void openBodyWeight() {
        onView(withId(R.id.progressFragment)).perform(click());
        onView(withId(R.id.action_body_weight)).perform(click());
    }

    private static void recordInDb(long grams, LocalDate date, String notes) {
        AtomicReference<String> id = new AtomicReference<>();
        container().bodyMeasurements.recordBodyWeight(grams, date, notes, id::set, error -> {
            throw new AssertionError(error);
        });
        assertNotNull(id.get());
    }

    private static int entryRowCount(ActivityScenario<MainActivity> scenario) {
        AtomicInteger count = new AtomicInteger();
        scenario.onActivity(activity -> {
            Fragment host = activity.getSupportFragmentManager().findFragmentById(R.id.nav_host);
            assertNotNull(host);
            for (Fragment child : host.getChildFragmentManager().getFragments()) {
                if (child instanceof BodyWeightFragment) {
                    ViewGroup list = child.requireView().findViewById(R.id.entries_list);
                    count.set(list.getChildCount());
                    return;
                }
            }
            throw new AssertionError("BodyWeightFragment not found");
        });
        assertTrue(count.get() >= 0);
        return count.get();
    }

    private static void advanceDays(long days) {
        ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                .advance(Duration.ofDays(days));
    }

    private static AppContainer container() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }
}
