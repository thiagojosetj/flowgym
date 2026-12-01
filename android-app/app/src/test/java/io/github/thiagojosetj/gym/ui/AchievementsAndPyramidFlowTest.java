package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.hasSibling;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withParentIndex;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.view.View;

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
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionSummary;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * End-to-end UI tests for exercise-scope techniques (PIR/PIV) and Phase 7 progressive
 * achievements (PRODUCT_SPEC §13, §18 Q5).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class AchievementsAndPyramidFlowTest {

    private static final String BENCH = "Supino reto com barra";

    @Test
    public void exercisePlanSheetConfiguresPyramidAndDisplaysBadgesAcrossTemplateSessionAndHistory() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.fab_new)).perform(click());
            onView(withId(R.id.name_input)).perform(replaceText("Treino Pirâmide"));

            onView(withId(R.id.button_add)).perform(click());
            onView(withId(R.id.search_input)).perform(replaceText("SUPINO RETO COM BARRA"));
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
            onView(withText(BENCH)).perform(click());
            onView(withText("Adicionar 1 exercício")).perform(click());

            // Configure PIR exercise-scope technique inside ExercisePlanSheet (keep 1 set for fast finish).
            onView(withText("3 séries × 12 reps")).perform(click());
            onView(setRowDialog(2, R.id.button_remove_set)).inRoot(isDialog()).perform(click());
            onView(setRowDialog(1, R.id.button_remove_set)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.button_exercise_technique)).inRoot(isDialog())
                    .perform(scrollTo(), click());
            onView(withText(containsString("PIR"))).inRoot(isDialog()).perform(click());
            onView(withId(R.id.button_exercise_technique_info)).inRoot(isDialog())
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.button_apply)).inRoot(isDialog()).perform(scrollTo(), click());

            // Template card displays the PIR badge before saving.
            onView(withId(R.id.list)).check(matches(hasDescendant(withText("PIR"))));
            onView(withId(R.id.action_save)).perform(click());

            // Start workout from template, complete its single set with 60 kg, and finish.
            onView(allOf(withId(R.id.button_more), hasSibling(withText("Treino Pirâmide"))))
                    .perform(click());
            onView(withText(R.string.session_start)).perform(click());
            onView(withText(containsString("PIR"))).check(matches(isDisplayed()));
            finishSingleSetWorkout("60", "10");

            onView(withText(R.string.summary_title)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(containsString("conquista"))).inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(containsString("Supino de ferro — Bronze"))).inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(R.string.summary_close)).inRoot(isDialog()).perform(click());

            // History detail preserves both PIR badge and unlocked achievements section (HIS-01).
            onView(withId(R.id.historyListFragment)).perform(click());
            onView(withText("Treino Pirâmide")).perform(click());
            onView(withId(R.id.session_achievements_card)).check(matches(isDisplayed()));
            onView(withId(R.id.session_achievements_card))
                    .check(matches(hasDescendant(withText(containsString("Supino de ferro — Bronze")))));
            onView(withId(R.id.list)).perform(RecyclerViewActions.scrollTo(
                    hasDescendant(withText(containsString("PIR")))));
            onView(withText(containsString("PIR"))).check(matches(isDisplayed()));
        }
    }

    @Test
    public void achievementsScreenFiltersByCategoryAndRetainsMedalsAfterSessionDelete() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            String tpl = saveTemplate("Treino Força", BENCH);
            String firstSession = performWorkout(tpl, 60d, 10);
            advanceDays(1);
            String secondSession = performWorkout(tpl, 80d, 10);
            assertNotNull(firstSession);

            // Navigate from Progresso -> Conquistas.
            openAchievements();

            onView(withId(R.id.summary_count))
                    .check(matches(withText(containsString("4 de 36 medalhas desbloqueadas"))));

            // Filter by Força: shows Supino de ferro (Prata).
            onView(withId(R.id.chip_strength)).perform(scrollTo(), click());
            onView(withId(R.id.list)).check(matches(hasDescendant(withText("Supino de ferro"))));
            onView(withId(R.id.list)).check(matches(hasDescendant(withText("Prata"))));

            // Filter by Recordes: shows Quebra-recordes (Bronze).
            onView(withId(R.id.chip_records)).perform(scrollTo(), click());
            onView(withId(R.id.list)).check(matches(hasDescendant(withText("Quebra-recordes"))));
            onView(withId(R.id.list)).check(matches(hasDescendant(withText("Bronze"))));

            // Delete the second session from history -> Q5 keeps Prata and Quebra-recordes unlocked.
            AtomicReference<Boolean> deleted = new AtomicReference<>(false);
            container().history.delete(secondSession, deleted::set, error -> {
                throw new AssertionError(error);
            });
            assertTrue(deleted.get());

            onView(withId(R.id.summary_count))
                    .check(matches(withText(containsString("4 de 36 medalhas desbloqueadas"))));
            onView(withId(R.id.chip_strength)).perform(scrollTo(), click());
            onView(withId(R.id.list)).check(matches(hasDescendant(withText("Prata"))));
        }
    }

    private static void openAchievements() {
        onView(withId(R.id.progressFragment)).perform(click());
        onView(withId(R.id.action_achievements)).perform(click());
    }

    private static void finishSingleSetWorkout(String weight, String reps) {
        onView(sessionRow(0, R.id.weight_input)).perform(replaceText(weight));
        onView(sessionRow(0, R.id.reps_input)).perform(replaceText(reps));
        onView(sessionRow(0, R.id.button_done)).perform(click());
        onView(withId(R.id.button_finish)).perform(click());
    }

    private static org.hamcrest.Matcher<View> sessionRow(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.list)), withParentIndex(index + 1))));
    }

    private static org.hamcrest.Matcher<View> setRowDialog(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.sets_container)), withParentIndex(index))));
    }

    private static String saveTemplate(String name, String exerciseName) {
        try {
            AppContainer app = container();
            String exerciseId = idOf(app, exerciseName);
            AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
            app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set, error -> {
                throw new AssertionError(error);
            });
            TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
            draft.rename(name);
            draft.addExercises(refs.get(), new TemplateDefaults(1, RepRange.exactly(10), 40, 90));
            AtomicReference<String> id = new AtomicReference<>();
            app.templates.save(draft, id::set, error -> {
                throw new AssertionError(error);
            });
            return id.get();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static String performWorkout(String templateId, double weightKg, int reps) {
        AppContainer app = container();
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId, sessionId::set, error -> {
            throw new AssertionError(error);
        });
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set, error -> {
            throw new AssertionError(error);
        });
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            app.activeSessions.confirmSet(sessionId.get(), set.id(),
                    new SetValues(Weight.of(weightKg, WeightUnit.KILOGRAM), reps, null, null, null),
                    () -> {
                    },
                    error -> {
                        throw new AssertionError(error);
                    });
        }
        AtomicReference<SessionSummary> summary = new AtomicReference<>();
        app.activeSessions.finish(sessionId.get(), summary::set, error -> {
            throw new AssertionError(error);
        });
        assertEquals(1, summary.get().performedSets());
        return sessionId.get();
    }

    private static String idOf(AppContainer app, String exerciseName) throws Exception {
        for (ExerciseSummary item : LiveDataTestUtil.getOrAwaitValue(
                app.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (item.name().equals(exerciseName)) {
                return item.id();
            }
        }
        throw new AssertionError("Missing exercise " + exerciseName);
    }

    private static void advanceDays(long days) {
        ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                .advance(Duration.ofDays(days));
    }

    private static AppContainer container() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }
}
