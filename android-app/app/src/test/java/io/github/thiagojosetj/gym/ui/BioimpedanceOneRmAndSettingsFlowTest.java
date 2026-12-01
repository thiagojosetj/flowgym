package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isNotChecked;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.prefs.UiPreferences;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.body.BodyWeightHistory;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * UI coverage for Delivery 3 offline features:
 * - Estimated 1RM (PRODUCT_SPEC §10 / Q6) in {@link io.github.thiagojosetj.gym.ui.progress.ExerciseProgressFragment};
 * - Phase 11 Bioimpedance collapsible section and display in body weight tracking;
 * - Remaining offline §16 settings (interface scale, post-set focus advance, routine reminders switch).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class BioimpedanceOneRmAndSettingsFlowTest {

    private static final String BENCH = "Supino reto com barra";

    @Test
    public void estimatedOneRmShowsEpleyUpToTenRepsAndExplainsWhenOnlyHigherRepsExist() {
        performWorkout(BENCH, 60.0, 15);

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openProgressOf(BENCH);

            onView(withId(R.id.record_rows)).perform(scrollTo());
            onView(allOf(
                    withId(R.id.record_rows),
                    hasDescendant(withText(R.string.pr_type_est_1rm)),
                    hasDescendant(withText(R.string.exercise_progress_est_1rm_unavailable))))
                    .check(matches(isDisplayed()));
        }

        // Advance one day and log 80 kg x 8 -> Epley 80 * (1 + 8/30) = 101.333 kg -> "101,3 kg"
        ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                .advance(Duration.ofDays(1));
        performWorkout(BENCH, 80.0, 8);

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openProgressOf(BENCH);

            onView(withId(R.id.record_rows)).perform(scrollTo());
            onView(allOf(
                    withId(R.id.record_rows),
                    hasDescendant(withText(R.string.pr_type_est_1rm)),
                    hasDescendant(withText(allOf(
                            containsString("101,33 kg"),
                            containsString("estimado"),
                            containsString("Epley"),
                            containsString("80 kg × 8"))))))
                    .check(matches(isDisplayed()));
        }
    }

    @Test
    public void bioimpedanceCollapsibleSectionValidatesSavesEditsAndRespectsWeightUnit()
            throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.progressFragment)).perform(click());
            onView(withId(R.id.action_body_weight)).perform(click());

            onView(withId(R.id.button_record_first)).perform(click());
            onView(withId(R.id.bioimpedance_section)).inRoot(isDialog())
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.button_toggle_bioimpedance)).inRoot(isDialog())
                    .check((view, e) -> assertEquals(
                            view.getContext().getString(R.string.body_bio_state_collapsed),
                            String.valueOf(ViewCompat.getStateDescription(view))));

            // Expand bioimpedance and check out-of-range error before saving.
            onView(withId(R.id.button_toggle_bioimpedance)).inRoot(isDialog())
                    .perform(scrollTo(), click());
            onView(withId(R.id.bioimpedance_section)).inRoot(isDialog())
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.button_toggle_bioimpedance)).inRoot(isDialog())
                    .check((view, e) -> assertEquals(
                            view.getContext().getString(R.string.body_bio_state_expanded),
                            String.valueOf(ViewCompat.getStateDescription(view))));
            onView(withId(R.id.weight_input)).inRoot(isDialog())
                    .perform(scrollTo(), replaceText("82.0"));
            onView(withId(R.id.body_fat_input)).inRoot(isDialog())
                    .perform(scrollTo(), replaceText("95"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(scrollTo(), click());
            onView(withText(containsString("1% e 80%"))).inRoot(isDialog())
                    .perform(scrollTo())
                    .check(matches(isDisplayed()));

            // Fix values and save valid bioimpedance metrics in kg.
            onView(withId(R.id.body_fat_input)).inRoot(isDialog())
                    .perform(scrollTo(), replaceText("16.5"));
            onView(withId(R.id.muscle_mass_input)).inRoot(isDialog())
                    .perform(scrollTo(), replaceText("38.0"));
            onView(withId(R.id.water_input)).inRoot(isDialog())
                    .perform(scrollTo(), replaceText("60.0"));
            onView(withId(R.id.visceral_fat_input)).inRoot(isDialog())
                    .perform(scrollTo(), replaceText("7"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(scrollTo(), click());

            onView(withId(R.id.latest_bioimpedance)).check(matches(allOf(
                    isDisplayed(),
                    withText(allOf(
                            containsString("Gordura (%): 16,5%"),
                            containsString("Massa muscular: 38 kg"),
                            containsString("Água (%): 60%"),
                            containsString("Gordura visceral (nível): 7"))))));
            onView(withId(R.id.entry_bioimpedance)).check(matches(allOf(
                    withEffectiveVisibility(Visibility.VISIBLE),
                    withText(containsString("Gordura (%): 16,5%")))));

            BodyWeightHistory history = LiveDataTestUtil.getOrAwaitValue(
                    container().bodyMeasurements.observeBodyWeightHistory());
            assertEquals(1, history.size());
            assertEquals(16.5d, history.latest().bioimpedance().get(BioimpedanceMetric.BODY_FAT_PERCENT), 0.01);
            assertEquals(38_000d, history.latest().bioimpedance().get(BioimpedanceMetric.MUSCLE_MASS_GRAMS), 1.0);

            // Switch unit to pounds and reopen edit: section auto-expands and displays lb (~83.8 lb).
            container().settings.setWeightUnit(WeightUnit.POUND);

            onView(withContentDescription("Mais opções para registro de 21 de set. de 2026"))
                    .perform(scrollTo(), click());
            onView(withText(R.string.body_weight_action_edit)).perform(click());
            onView(withId(R.id.bioimpedance_section)).inRoot(isDialog())
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.muscle_mass_input)).inRoot(isDialog())
                    .perform(scrollTo())
                    .check(matches(withText("83,78")));
            onView(withId(R.id.muscle_mass_input)).inRoot(isDialog())
                    .perform(scrollTo(), replaceText("88.2"));
            onView(withId(R.id.button_save)).inRoot(isDialog()).perform(scrollTo(), click());

            onView(withId(R.id.latest_bioimpedance)).check(matches(allOf(
                    isDisplayed(),
                    withText(containsString("Massa muscular: 88,2 lb")))));
        }
    }

    @Test
    public void settingsUiScalePostSetAdvanceAndRoutineRemindersPersistAcrossRecreation()
            throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withContentDescription(R.string.action_settings)).perform(click());

            // Defaults: DEFAULT scale, both switches ON.
            onView(withId(R.id.ui_scale_default)).perform(scrollTo()).check(matches(isChecked()));
            onView(withId(R.id.switch_post_set_advance)).perform(scrollTo()).check(matches(isChecked()));
            onView(withId(R.id.switch_routine_reminders)).perform(scrollTo()).check(matches(isChecked()));

            // Change scale to EXPANDED and turn both switches OFF.
            onView(withId(R.id.ui_scale_expanded)).perform(scrollTo(), click());
            onView(withId(R.id.switch_post_set_advance)).perform(scrollTo(), click());
            onView(withId(R.id.switch_routine_reminders)).perform(scrollTo(), click());

            AppSettings persisted = LiveDataTestUtil.getOrAwaitValue(
                    container().settings.observeSettings());
            assertFalse(persisted.postSetAdvanceFocus());
            assertFalse(persisted.routineRemindersEnabled());
            assertEquals(UiPreferences.UiScale.EXPANDED, container().uiPreferences.uiScale());

            scenario.recreate();

            scenario.onActivity(activity -> assertEquals(
                    UiPreferences.UiScale.EXPANDED.factor(),
                    activity.getResources().getConfiguration().fontScale,
                    0.01f));
            onView(withId(R.id.ui_scale_expanded)).perform(scrollTo()).check(matches(isChecked()));
            onView(withId(R.id.switch_post_set_advance)).perform(scrollTo()).check(matches(isNotChecked()));
            onView(withId(R.id.switch_routine_reminders)).perform(scrollTo()).check(matches(isNotChecked()));
        }
    }

    @Test
    public void progressTabKeepsBottomNavigationVisibleForDirectTabSwitching() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.progressFragment)).perform(click());

            onView(withId(R.id.bottom_nav)).check(matches(isDisplayed()));
            onView(withId(R.id.homeFragment)).perform(click());
            onView(withId(R.id.button_manage_routines)).check(matches(isDisplayed()));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void openProgressOf(String exerciseName) {
        onView(withId(R.id.exerciseLibraryFragment)).perform(click());
        onView(withId(R.id.list))
                .perform(RecyclerViewActions.scrollTo(hasDescendant(withText(exerciseName))));
        onView(withText(exerciseName)).perform(click());
        onView(withId(R.id.open_progress)).perform(click());
    }

    private static void performWorkout(String exerciseName, @Nullable Double kilos, int reps) {
        AppContainer app = container();
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Treino " + exerciseName);
        draft.addExercises(refsOf(app, exerciseName),
                new TemplateDefaults(2, RepRange.exactly(reps),
                        TemplateDefaults.DEFAULT_DURATION_SECONDS, 90));
        AtomicReference<String> templateId = new AtomicReference<>();
        app.templates.save(draft, templateId::set, BioimpedanceOneRmAndSettingsFlowTest::rethrow);
        assertNotNull(templateId.get());

        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId.get(), sessionId::set,
                BioimpedanceOneRmAndSettingsFlowTest::rethrow);
        assertNotNull(sessionId.get());

        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set,
                BioimpedanceOneRmAndSettingsFlowTest::rethrow);
        Weight weight = kilos == null ? null : Weight.of(kilos, WeightUnit.KILOGRAM);
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            app.activeSessions.confirmSet(sessionId.get(), set.id(),
                    new SetValues(weight, reps, null, null, null),
                    () -> done.set(true), BioimpedanceOneRmAndSettingsFlowTest::rethrow);
            assertTrue(done.get());
        }
        app.activeSessions.finish(sessionId.get(), summary -> { },
                BioimpedanceOneRmAndSettingsFlowTest::rethrow);
    }

    private static List<ExerciseRef> refsOf(AppContainer app, String exerciseName) {
        List<ExerciseSummary> library;
        try {
            library = LiveDataTestUtil.getOrAwaitValue(
                    app.exercises.observeLibrary(ExerciseFilter.none()));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        for (ExerciseSummary summary : library) {
            if (summary.name().equals(exerciseName)) {
                AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
                app.exercises.loadRefs(Collections.singletonList(summary.id()), refs::set,
                        BioimpedanceOneRmAndSettingsFlowTest::rethrow);
                return refs.get();
            }
        }
        throw new AssertionError("Sem exercicio " + exerciseName);
    }

    private static AppContainer container() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }

    private static void rethrow(Throwable error) {
        throw new AssertionError(error);
    }
}
