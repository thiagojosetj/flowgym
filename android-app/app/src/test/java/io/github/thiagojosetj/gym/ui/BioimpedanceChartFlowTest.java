package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertNotNull;

import androidx.annotation.Nullable;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * Flow tests for bioimpedance trend charts and honest omission reporting in
 * {@link io.github.thiagojosetj.gym.ui.progress.BodyWeightFragment} (PRODUCT_SPEC PRG-05 & §15).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class BioimpedanceChartFlowTest {

    @Test
    public void metricSelectorStaysHiddenWhenOnlyBodyWeightExists() {
        recordInDb(81_000L, LocalDate.of(2026, 9, 10), null);
        advanceDays(2);
        recordInDb(80_500L, LocalDate.of(2026, 9, 12), null);

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();

            onView(withId(R.id.chart_card)).check(matches(isDisplayed()));
            onView(withId(R.id.chart_metric_scroll))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.chart_omitted_note))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }

    @Test
    public void switchingToBioimpedanceMetricPlotsTenthsReportsOmittedEntriesAndRespectsPoundUnit() {
        Map<BioimpedanceMetric, Double> bio1 = new EnumMap<>(BioimpedanceMetric.class);
        bio1.put(BioimpedanceMetric.BODY_FAT_PERCENT, 18.2d);
        bio1.put(BioimpedanceMetric.MUSCLE_MASS_GRAMS, (double) WeightUnit.POUND.toGrams(84.0));

        Map<BioimpedanceMetric, Double> bio3 = new EnumMap<>(BioimpedanceMetric.class);
        bio3.put(BioimpedanceMetric.BODY_FAT_PERCENT, 17.6d);
        bio3.put(BioimpedanceMetric.MUSCLE_MASS_GRAMS, (double) WeightUnit.POUND.toGrams(85.0));

        recordInDb(82_000L, LocalDate.of(2026, 9, 10), bio1);
        advanceDays(2);
        recordInDb(81_500L, LocalDate.of(2026, 9, 12), null);
        advanceDays(2);
        recordInDb(81_000L, LocalDate.of(2026, 9, 14), bio3);

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();

            onView(withId(R.id.chart_metric_scroll))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.chip_metric_weight)).check(matches(isChecked()));
            onView(withId(R.id.chip_metric_body_fat))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.chip_metric_muscle_mass))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.chip_metric_water))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withId(R.id.chip_metric_body_fat)).perform(scrollTo(), click());

            onView(withId(R.id.chart_card)).check(matches(isDisplayed()));
            onView(withId(R.id.chart_caption)).check(matches(withText("Gordura (%)")));
            onView(withId(R.id.chart_reading)).check(matches(withText("14 set. · 17,6%")));
            onView(withId(R.id.chart_omitted_note)).check(matches(allOf(
                    withEffectiveVisibility(Visibility.VISIBLE),
                    withText("1 registro do período sem Gordura (%) não entrou no gráfico."))));
            onView(withId(R.id.chart)).check(matches(withContentDescription(allOf(
                    containsString("Gordura (%)"),
                    containsString("2 registros"),
                    containsString("17,6%"),
                    containsString("18,2%")))));

            container().settings.setWeightUnit(WeightUnit.POUND);
            onView(withId(R.id.chip_metric_muscle_mass)).perform(scrollTo(), click());

            onView(withId(R.id.chart_caption)).check(matches(withText("Massa muscular (lb)")));
            onView(withId(R.id.chart_reading)).check(matches(withText("14 set. · 85 lb")));
            onView(withId(R.id.chart_omitted_note)).check(matches(allOf(
                    withEffectiveVisibility(Visibility.VISIBLE),
                    withText("1 registro do período sem Massa muscular não entrou no gráfico."))));
        }
    }

    @Test
    public void singlePointAndEmptyWindowForBioimpedanceShowHonestNotesWithoutDrawingChart() {
        recordInDb(82_000L, LocalDate.of(2026, 9, 10),
                Collections.singletonMap(BioimpedanceMetric.WATER_PERCENT, 60.2d));
        for (int i = 1; i <= 5; i++) {
            advanceDays(1);
            recordInDb(82_000L - (i * 300L), LocalDate.of(2026, 9, 10 + i), null);
        }

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();

            onView(withId(R.id.chip_metric_water)).perform(scrollTo(), click());
            onView(withId(R.id.chart_card)).check(matches(not(isDisplayed())));
            onView(withId(R.id.chart_note)).check(matches(allOf(
                    withEffectiveVisibility(Visibility.VISIBLE),
                    withText("O gráfico de Água (%) precisa de pelo menos dois registros no período."))));

            onView(withId(R.id.window_5)).perform(scrollTo(), click());
            onView(withId(R.id.chart_card)).check(matches(not(isDisplayed())));
            onView(withId(R.id.chart_note)).check(matches(allOf(
                    withEffectiveVisibility(Visibility.VISIBLE),
                    withText("Nenhum registro de Água (%) no período selecionado."))));
        }
    }

    @Test
    public void deletingLastEntryWithSelectedBioimpedanceMetricFallsBackToBodyWeight() {
        recordInDb(82_000L, LocalDate.of(2026, 9, 10), null);
        advanceDays(2);
        recordInDb(81_500L, LocalDate.of(2026, 9, 12), null);
        advanceDays(2);
        recordInDb(81_000L, LocalDate.of(2026, 9, 14),
                Collections.singletonMap(BioimpedanceMetric.VISCERAL_FAT, 7.0d));

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openBodyWeight();

            onView(withId(R.id.chip_metric_visceral_fat)).perform(scrollTo(), click());
            onView(withId(R.id.chart_card)).check(matches(not(isDisplayed())));
            onView(withId(R.id.chart_note)).check(matches(
                    withText("O gráfico de Gordura visceral (nível) precisa de pelo menos dois registros no período.")));

            onView(withContentDescription("Mais opções para registro de 14 de set. de 2026"))
                    .perform(scrollTo(), click());
            onView(withText(R.string.body_weight_action_delete)).perform(click());
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.chart_metric_scroll))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.chart_card)).check(matches(isDisplayed()));
            onView(withId(R.id.chart_caption)).check(matches(withText("Peso corporal (kg)")));
            onView(withId(R.id.chart_reading)).check(matches(withText("12 set. · 81,5 kg")));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void openBodyWeight() {
        onView(withId(R.id.progressFragment)).perform(click());
        onView(withId(R.id.action_body_weight)).perform(click());
    }

    private static void recordInDb(long grams, LocalDate date,
                                   @Nullable Map<BioimpedanceMetric, Double> bio) {
        AtomicReference<String> id = new AtomicReference<>();
        container().bodyMeasurements.recordBodyWeight(grams, date, null, bio, id::set, error -> {
            throw new AssertionError(error);
        });
        assertNotNull(id.get());
    }

    private static void advanceDays(long days) {
        ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                .advance(Duration.ofDays(days));
    }

    private static AppContainer container() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }
}
