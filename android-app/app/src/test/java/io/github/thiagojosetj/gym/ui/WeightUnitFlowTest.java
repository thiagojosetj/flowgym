package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.hasSibling;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withHint;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withParentIndex;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.database.Cursor;
import android.os.Looper;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.Collections;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * Configurable load unit (PRODUCT_SPEC §16, ADR-0008): storage stays in grams, while every screen
 * converts on input and display.
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class WeightUnitFlowTest {

    private static final String BARBELL_BENCH = "Supino reto com barra";
    private static final String DUMBBELL_CURL = "Rosca martelo";

    @Test
    public void selectingPoundsInSettingsPersistsAcrossRecreatedScreens() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSettings();
            onView(withId(R.id.unit_kg)).perform(scrollTo()).check(matches(isChecked()));
            onView(withId(R.id.unit_lb)).perform(scrollTo(), click());

            scenario.recreate();

            onView(withId(R.id.unit_lb)).perform(scrollTo()).check(matches(isChecked()));
        }
    }

    @Test
    public void templateEditorPlanSheetAndActiveWorkoutUseSelectedPoundUnitAndStoreGrams() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            selectPoundsInSettings();

            // Create template with a barbell exercise (TOTAL) and a dumbbell exercise (PER_IMPLEMENT).
            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.fab_new)).perform(click());
            onView(withId(R.id.name_input)).perform(replaceText("Treino LB"));
            onView(withId(R.id.button_add)).perform(click());
            onView(withId(R.id.search_input)).perform(replaceText("supino reto"));
            waitForSearchDebounce();
            onView(withText(BARBELL_BENCH)).perform(click());
            onView(withId(R.id.search_input)).perform(replaceText("martelo"));
            waitForSearchDebounce();
            onView(withText(DUMBBELL_CURL)).perform(click());
            onView(withText("Adicionar 2 exercícios")).perform(click());

            // ExercisePlanSheet on barbell: suffix shows "lb" and saved grams come from POUND.
            onView(allOf(withId(R.id.plan), hasSibling(withText(BARBELL_BENCH)))).perform(click());
            onView(planRow(0, R.id.weight_input)).inRoot(isDialog()).perform(replaceText("100"));
            onView(withId(R.id.button_copy_first)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.button_apply)).inRoot(isDialog()).perform(scrollTo(), click());
            onView(withText("3 séries × 12 reps · 100 lb")).check(matches(isDisplayed()));

            // ExercisePlanSheet on dumbbell: loadHint shows "lb por halter" and card shows "lb por halter".
            onView(allOf(withId(R.id.plan), hasSibling(withText(DUMBBELL_CURL)))).perform(click());
            onView(withId(R.id.load_hint)).inRoot(isDialog())
                    .check(matches(withText(containsString("lb por halter"))));
            onView(planRow(0, R.id.weight_input)).inRoot(isDialog()).perform(replaceText("25"));
            onView(withId(R.id.button_copy_first)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.button_apply)).inRoot(isDialog()).perform(scrollTo(), click());
            onView(withText("3 séries × 12 reps · 25 lb por halter")).check(matches(isDisplayed()));

            onView(withId(R.id.action_save)).perform(click());

            // Storage is still grams (100 lb -> 45359 g, 25 lb -> 11340 g).
            AppContainer app = appContainer();
            try (Cursor c = app.database.getOpenHelper().getReadableDatabase().query(
                    "SELECT target_weight_g FROM template_set ORDER BY target_weight_g DESC")) {
                assertTrue(c.moveToFirst());
                assertEquals(Weight.of(100, WeightUnit.POUND).grams(), c.getLong(0));
            }

            // Start active workout: planned text, field hints ("lb" and "lb/halter"), input and summary in lb.
            onView(withId(R.id.button_more)).perform(click());
            onView(withText(R.string.session_start)).perform(click());

            // Row 1 (first set of barbell bench): planned in lb, field label "lb".
            onView(sessionRow(1, R.id.planned)).check(matches(withText(containsString("100 lb"))));
            onView(sessionRow(1, R.id.weight_layout)).check(matches(hasHintText("lb")));
            onView(sessionRow(1, R.id.weight_input)).perform(replaceText("100"));
            onView(sessionRow(1, R.id.reps_input)).perform(replaceText("10"));
            onView(sessionRow(1, R.id.button_done)).perform(click());

            // Collapse barbell bench so dumbbell curl's set 0 moves into position 2, on screen.
            onView(withText(BARBELL_BENCH)).perform(click());
            onView(sessionRow(2, R.id.planned)).check(matches(withText(containsString("25 lb/halter"))));
            onView(sessionRow(2, R.id.weight_layout)).check(matches(hasHintText("lb/halter")));
            onView(sessionRow(2, R.id.weight_input)).perform(replaceText("25"));
            onView(sessionRow(2, R.id.reps_input)).perform(replaceText("10"));
            onView(sessionRow(2, R.id.button_done)).perform(click());

            // Finish and verify summary volume in lb: (100 * 10) + (2 * 25 * 10) = 1500 lb (with gram rounding).
            onView(withId(R.id.button_finish)).perform(click());
            onView(withText(R.string.finish_confirm)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.summary_title)).inRoot(isDialog()).check(matches(isDisplayed()));
            long expectedVolumeGrams = Weight.of(100, WeightUnit.POUND).grams() * 10
                    + Weight.of(25, WeightUnit.POUND).grams() * 2 * 10;
            String expectedSummaryLb = io.github.thiagojosetj.gym.ui.common.NumberInput.formatDecimal(
                    WeightUnit.POUND.fromGrams(expectedVolumeGrams), java.util.Locale.forLanguageTag("pt-BR"));
            onView(withText(containsString(expectedSummaryLb + " lb"))).inRoot(isDialog())
                    .check(matches(isDisplayed()));
        }
    }

    @Test
    public void historyDetailExerciseProgressAndPeriodProgressDisplaySelectedPounds() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            selectPoundsInSettings();

            // Perform two sessions in pounds (45 lb then 50 lb on barbell, plus 20 lb/halter dumbbell).
            AppContainer app = appContainer();
            String barbellId = findExerciseId(app, BARBELL_BENCH);
            String dumbbellId = findExerciseId(app, DUMBBELL_CURL);

            // Session 1: 100 lb x 10 (3 sets) + 25 lb/halter x 10 (3 sets)
            String templateId = saveTemplate(app, "Treino A", barbellId, dumbbellId);
            performProgrammaticWorkout(app, templateId, barbellId, dumbbellId, 100, 25);
            ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                    .advance(Duration.ofDays(7));
            // Session 2 (same template, renamed so the history list distinguishes it): 110 lb + 30 lb/halter
            renameTemplate(app, templateId, "Treino B");
            performProgrammaticWorkout(app, templateId, barbellId, dumbbellId, 110, 30);

            // 1. History Detail (SessionDetailFragment): summary, comparison delta, and set rows in lb.
            onView(withId(R.id.historyListFragment)).perform(click());
            onView(withText("Treino B")).perform(click());
            onView(withId(R.id.volume)).check(matches(withText(containsString("lb"))));
            // Comparison volume delta between sessions.
            onView(withId(R.id.list)).perform(RecyclerViewActions.scrollTo(
                    hasDescendant(withId(R.id.comparison_volume))));
            onView(withId(R.id.comparison_volume))
                    .check(matches(withText(containsString("lb"))));
            // PR highlight card in SessionDetailFragment displays the broken PR in lb/halter.
            onView(allOf(withId(R.id.session_record_line),
                    withText(containsString("35 lb/halter")))).check(matches(isDisplayed()));
            // Set row for dumbbell shows "lb/halter" (scoped to R.id.performed so the PR card does not collide).
            onView(withId(R.id.list)).perform(RecyclerViewActions.scrollTo(
                    hasDescendant(allOf(withId(R.id.performed),
                            withText(containsString("35 lb/halter"))))));
            onView(allOf(withId(R.id.performed),
                    withText(containsString("35 lb/halter")))).check(matches(isDisplayed()));

            // 2. Period Progress (ProgressFragment): switch to Month (both Sept sessions) -> totals & chart in lb.
            pressBack();
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.kind_month)).perform(click());
            onView(withId(R.id.volume)).check(matches(withText(containsString("lb"))));
            onView(withId(R.id.chart_reading)).perform(scrollTo())
                    .check(matches(withText(containsString("lb"))));

            // 3. Exercise Progress (ExerciseProgressFragment): records, reps-at-load, chart and session rows in lb.
            pressBack(); // back to top-level History tab where bottom navigation is visible
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            onView(withId(R.id.search_input)).perform(replaceText("martelo"));
            waitForSearchDebounce();
            onView(withText(DUMBBELL_CURL)).perform(click());
            onView(withId(R.id.open_progress)).perform(scrollTo(), click());

            onView(allOf(withId(R.id.record_value),
                    hasSibling(withText(R.string.exercise_progress_record_max_load))))
                    .check(matches(withText(containsString("35 lb/halter"))));
            onView(withId(R.id.chart_reading)).perform(scrollTo())
                    .check(matches(withText(containsString("lb"))));
            onView(allOf(withId(R.id.session_counts),
                    isDescendantOfA(allOf(withParent(withId(R.id.session_rows)),
                            hasDescendant(withText("28 de set. de 2026"))))))
                    .perform(scrollTo())
                    .check(matches(withText(containsString("35 lb/halter"))));

            // Switching back to kg re-renders the exact same stored grams in kg (ADR-0008).
            pressBack();
            pressBack();
            onView(withId(R.id.homeFragment)).perform(click());
            openSettings();
            onView(withId(R.id.unit_kg)).perform(scrollTo(), click());
            pressBack();
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            onView(withText(DUMBBELL_CURL)).perform(click());
            onView(withId(R.id.open_progress)).perform(scrollTo(), click());
            String expectedKg = io.github.thiagojosetj.gym.ui.common.NumberInput.formatDecimal(
                    WeightUnit.KILOGRAM.fromGrams(Weight.of(35, WeightUnit.POUND).grams()),
                    java.util.Locale.forLanguageTag("pt-BR"));
            onView(allOf(withId(R.id.record_value),
                    hasSibling(withText(R.string.exercise_progress_record_max_load))))
                    .check(matches(withText(containsString(expectedKg + " kg/halter"))));
        }
    }

    @Test
    public void switchingUnitWithUnconfirmedWeightDraftPreservesTypedGrams() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            AppContainer app = appContainer();
            String barbellId = findExerciseId(app, BARBELL_BENCH);
            String dumbbellId = findExerciseId(app, DUMBBELL_CURL);
            saveTemplate(app, "Treino F6", barbellId, dumbbellId);

            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.button_more)).perform(click());
            onView(withText(R.string.session_start)).perform(click());

            // Type 100 while the active unit is still kg, without confirming the set or leaving.
            onView(sessionRow(1, R.id.weight_input)).perform(replaceText("100"));

            // Switch unit to lb while the draft is still in memory: ActiveSessionViewModel must flush
            // under lastWeightUnit (kg -> 100_000 g), NOT nextUnit (lb -> 45_359 g).
            app.settings.setWeightUnit(WeightUnit.POUND);
            shadowOf(Looper.getMainLooper()).idle();

            try (Cursor c = app.database.getOpenHelper().getReadableDatabase().query(
                    "SELECT weight_g FROM set_log WHERE weight_g IS NOT NULL")) {
                assertTrue(c.moveToFirst());
                assertEquals(Weight.of(100, WeightUnit.KILOGRAM).grams(), c.getLong(0));
            }
            onView(sessionRow(1, R.id.weight_layout)).check(matches(hasHintText("lb")));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void selectPoundsInSettings() throws Exception {
        openSettings();
        onView(withId(R.id.unit_lb)).perform(scrollTo(), click());
        AppSettings current = LiveDataTestUtil.getOrAwaitValue(appContainer().settings.observeSettings());
        assertEquals(WeightUnit.POUND, current.weightUnit());
        pressBack();
    }

    private static void openSettings() {
        onView(withContentDescription(R.string.action_settings)).perform(click());
    }

    private static AppContainer appContainer() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }

    private static String findExerciseId(AppContainer app, String name) throws Exception {
        for (ExerciseSummary item : LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (name.equals(item.name())) {
                return item.id();
            }
        }
        throw new AssertionError("Missing exercise: " + name);
    }

    private static String saveTemplate(AppContainer app, String templateName,
                                       String barbellId, String dumbbellId) {
        var refs = new java.util.concurrent.atomic.AtomicReference<java.util.List<io.github.thiagojosetj.gym.domain.template.ExerciseRef>>();
        app.exercises.loadRefs(java.util.Arrays.asList(barbellId, dumbbellId), refs::set,
                e -> { throw new AssertionError(e); });
        var draft = io.github.thiagojosetj.gym.domain.template.TemplateDraft.newTemplate(app.ids);
        draft.rename(templateName);
        draft.addExercises(refs.get(), io.github.thiagojosetj.gym.domain.settings.AppSettings.standard().templateDefaults());
        var templateId = new java.util.concurrent.atomic.AtomicReference<String>();
        app.templates.save(draft, templateId::set, e -> { throw new AssertionError(e); });
        return templateId.get();
    }

    private static void renameTemplate(AppContainer app, String templateId, String newName) {
        var loaded = new java.util.concurrent.atomic.AtomicReference<io.github.thiagojosetj.gym.domain.template.TemplateDraft>();
        app.templates.loadDraft(templateId, loaded::set, e -> { throw new AssertionError(e); });
        loaded.get().rename(newName);
        app.templates.save(loaded.get(), id -> { }, e -> { throw new AssertionError(e); });
    }

    private static void performProgrammaticWorkout(AppContainer app, String templateId,
                                                   String barbellId, String dumbbellId,
                                                   double barbellLb, double dumbbellLb) throws Exception {
        var sessionId = new java.util.concurrent.atomic.AtomicReference<String>();
        app.activeSessions.startFromTemplate(templateId, sessionId::set, e -> { throw new AssertionError(e); });
        io.github.thiagojosetj.gym.domain.session.ActiveSession session =
                LiveDataTestUtil.getOrAwaitValue(app.activeSessions.observeSession(sessionId.get()));
        for (var ex : session.exercises()) {
            double baseLb = ex.exerciseId().equals(barbellId) ? barbellLb : dumbbellLb;
            for (int i = 0; i < ex.sets().size(); i++) {
                var set = ex.sets().get(i);
                double lb = ex.exerciseId().equals(dumbbellId) && i == 0 ? baseLb + 5 : baseLb;
                var values = new io.github.thiagojosetj.gym.domain.session.SetValues(
                        Weight.of(lb, WeightUnit.POUND), 10, null, null, null);
                app.activeSessions.confirmSet(sessionId.get(), set.id(), values, () -> { },
                        e -> { throw new AssertionError(e); });
            }
        }
        app.activeSessions.finish(sessionId.get(), s -> { }, e -> { throw new AssertionError(e); });
    }

    private static Matcher<View> planRow(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.sets_container)), withParentIndex(index))));
    }

    private static Matcher<View> sessionRow(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.list)), withParentIndex(index))));
    }

    private static Matcher<View> hasHintText(String expectedHint) {
        return new org.hamcrest.TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(View item) {
                if (!(item instanceof com.google.android.material.textfield.TextInputLayout til)) {
                    return false;
                }
                CharSequence hint = til.getHint();
                return hint != null && expectedHint.equals(hint.toString());
            }

            @Override
            public void describeTo(org.hamcrest.Description description) {
                description.appendText("TextInputLayout with hint ").appendValue(expectedHint);
            }
        };
    }

    private static void waitForSearchDebounce() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
    }
}
