package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import android.view.MotionEvent;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.core.app.ActivityScenario;
import io.github.thiagojosetj.gym.ui.progress.SessionChartView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class BodyCompositionFlowTest {
    @Test public void trendsUseOnlyReportedValuesAndKeepMetricAcrossRotation() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_composition)).perform(click());
            onView(withId(R.id.composition_trend)).check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withHint("Peso (kg)")).perform(replaceText("78"));
            onView(withId(R.id.composition_save)).perform(scrollTo(), click());
            onView(withId(R.id.composition_chart)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.composition_note)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.composition_readout)).check(matches(withText(containsString("78 kg"))));

            app.clock().advanceDays(1);
            onView(withHint("Gordura corporal (%)")).perform(scrollTo(), replaceText("18,25"));
            onView(withId(R.id.composition_save)).perform(scrollTo(), click());
            // Two dates, but only one weight. An absent field cannot create a zero.
            onView(withId(R.id.composition_chart)).check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.composition_missing)).check(matches(withText("Medições sem esse campo · 1")));

            app.clock().advanceDays(1);
            onView(withHint("Gordura corporal (%)")).perform(scrollTo(), replaceText("0"));
            onView(withId(R.id.composition_save)).perform(scrollTo(), click());
            onView(withId(R.id.composition_metric)).perform(scrollTo(), click());
            onView(withText("Gordura corporal")).inRoot(isDialog()).perform(click());
            scenario.recreate();
            onView(withId(R.id.composition_chart)).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.composition_chart)).check(matches(withContentDescription(
                    containsString("Gordura corporal em %"))));
            onView(withId(R.id.composition_chart)).check((view, missing) -> {
                if (missing != null) throw missing;
                assertEquals(1, ((SessionChartView) view).selectedIndex());
            });
            onView(withId(R.id.composition_readout)).check(matches(withText(containsString("0 %"))));
            onView(withId(R.id.composition_readout)).check(matches(withText(containsString("2026"))));
            onView(withId(R.id.composition_chart)).check((view, missing) -> {
                if (missing != null) throw missing;
                MotionEvent down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 0f, 10f, 0);
                try {
                    view.onTouchEvent(down);
                } finally {
                    down.recycle();
                }
            });
            onView(withId(R.id.composition_readout)).check(matches(withText(containsString("18,25 %"))));
            String day = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
                    .withLocale(java.util.Locale.forLanguageTag("pt-BR")).format(java.time.LocalDate.of(2026, 9, 22));
            onView(withId(R.id.composition_readout)).check(matches(withText(containsString(day))));
            onView(withText("Gordura corporal (18,25 %)")).perform(scrollTo()).check(matches(isDisplayed()));
        }
    }

    @Test public void unreadableMeasurementIsCountedAndCannotCreateAChart() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            app.container().bodyComposition.add(java.util.Collections.singletonMap("WEIGHT", 72000L),
                    () -> {}, error -> { throw new AssertionError(error); });
            app.container().database.getOpenHelper().getWritableDatabase().execSQL(
                    "UPDATE body_metric_value SET value = 1.5");
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_composition)).perform(click());
            onView(withId(R.id.composition_status)).check(matches(withText(
                    app.getString(R.string.composition_omitted, 1))));
            onView(withId(R.id.composition_trend)).check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }

    @Test public void manualMeasurementsKeepDraftAcrossRotationAndDeletion() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_composition)).perform(click());
            onView(withHint("Peso (kg)")).perform(replaceText("80,5"));
            onView(withId(R.id.composition_save)).perform(scrollTo(), click());
            onView(withHint("Peso (kg)")).perform(replaceText("81"));
            scenario.recreate();
            onView(withHint("Peso (kg)")).check(matches(withText("81")));
            onView(withText("Peso (80,5 kg)")).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText(R.string.composition_delete)).perform(scrollTo(), click());
            onView(withText(R.string.composition_delete)).inRoot(isDialog()).perform(click());
            onView(withHint("Peso (kg)")).perform(scrollTo()).check(matches(withText("81")));
            onView(withText(R.string.composition_empty)).perform(scrollTo()).check(matches(isDisplayed()));
        }
    }
    @Test public void rejectedPasteCannotSilentlySubmitAnOlderWeight() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_composition)).perform(click());
            onView(withHint("Peso (kg)")).perform(replaceText("80"));
            onView(withHint("Peso (kg)")).check((view, missing) -> {
                if (missing != null) throw missing;
                android.text.Editable value = ((android.widget.EditText) view).getText();
                value.replace(0, value.length(), "000000000000000000000000000000001");
                org.junit.Assert.assertEquals("80", value.toString());
            });
            onView(withId(R.id.composition_save)).perform(scrollTo(), click());
            onView(withText(R.string.composition_empty)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withHint("Peso (kg)")).perform(scrollTo(), replaceText("81"));
            onView(withId(R.id.composition_save)).perform(scrollTo(), click());
            onView(withText("Peso (81 kg)")).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
        }
    }

    @Test public void poundsRoundToWholeGramsAndCannotDeleteFromWeightHistory() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());
            onView(withId(R.id.unit_lb)).perform(scrollTo(), click());
            androidx.test.espresso.Espresso.pressBack();
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.open_composition)).perform(click());
            onView(withHint("Peso (lb)")).perform(replaceText("180"));
            onView(withId(R.id.composition_save)).perform(scrollTo(), click());
            // 180 lb rounds to 81,647 g, displayed at three decimal places.
            onView(withText("Peso (180,001 lb)")).perform(scrollTo()).check(matches(isDisplayed()));
            androidx.test.espresso.Espresso.pressBack();
            onView(withId(R.id.open_body_weight)).perform(click());
            onView(withText(containsString("abra Bioimpedância"))).check(matches(isDisplayed()));
            onView(withId(R.id.delete_weight)).check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }

}
