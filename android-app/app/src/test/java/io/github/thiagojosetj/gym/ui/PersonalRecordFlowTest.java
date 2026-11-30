package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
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
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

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
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * End-to-end UI verification for personal record history (PRG-03) and session PR highlights
 * (HIS-01, PRODUCT_SPEC §10).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class PersonalRecordFlowTest {

    private static final String DUMBBELL_BENCH = "Supino reto com halteres";
    private static final String PUSH_UPS = "Flexão de braços";

    @Test
    public void finishSummaryCelebratesBrokenRecordsAndNeverBaselines() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            // Session 1 via UI: baseline -> no PR banner in the finish dialog.
            String tpl = saveTemplate("Treino PR 1", DUMBBELL_BENCH);
            startTemplateThroughUi("Treino PR 1");
            finishCurrentWorkoutWithLoad("20", "10");

            onView(withText(R.string.summary_title)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(containsString("recorde pessoal"))).inRoot(isDialog())
                    .check(doesNotExist());
            onView(withText(R.string.summary_close)).inRoot(isDialog()).perform(click());

            // Session 2 via UI: beats baseline with dumbbells -> dialog lists PRs with /halter.
            aWeekLater();
            startTemplateFromId(tpl);
            onView(withId(R.id.homeFragment)).perform(click());
            onView(withId(R.id.banner_action)).perform(click());
            finishCurrentWorkoutWithLoad("25", "10");

            onView(withText(R.string.summary_title)).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(containsString("3 novos recordes pessoais (PR)"))).inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText(containsString("25 kg/halter"))).inRoot(isDialog())
                    .check(matches(isDisplayed()));
        }
    }

    @Test
    public void sessionDetailShowsPrCardAndExerciseBadgeOnlyWhenRecordsWereBroken() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            String tpl1 = saveTemplate("Treino Base", DUMBBELL_BENCH);
            performWorkout(tpl1, 20d, 10);
            aWeekLater();
            String tpl2 = saveTemplate("Treino Recorde", DUMBBELL_BENCH);
            performWorkout(tpl2, 24d, 10);

            onView(withId(R.id.historyListFragment)).perform(click());
            onView(withText("Treino Base")).perform(click());
            onView(withId(R.id.session_records_card))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.list)).perform(RecyclerViewActions.scrollTo(
                    hasDescendant(withId(R.id.exercise_pr_badge))));
            onView(withId(R.id.exercise_pr_badge))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            androidx.test.espresso.Espresso.pressBack();
            onView(withText("Treino Recorde")).perform(click());
            onView(withId(R.id.session_records_card)).check(matches(isDisplayed()));
            onView(withId(R.id.session_records_card))
                    .check(matches(hasDescendant(withText(containsString("24 kg/halter")))));
            onView(withId(R.id.list)).perform(RecyclerViewActions.scrollTo(
                    hasDescendant(withId(R.id.exercise_pr_badge))));
            onView(withId(R.id.exercise_pr_badge))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
        }
    }

    @Test
    public void exerciseProgressShowsPrHistoryNewestFirstAndKeepsItIndependentOfWindow() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            String tpl = saveTemplate("Treino Histórico PR", DUMBBELL_BENCH);
            // 6 sessions so the window_5 filter hides the baseline session, while PR history stays intact.
            performWorkout(tpl, 20d, 10); // 21 de set. (baseline)
            for (int i = 1; i <= 5; i++) {
                aWeekLater();
                performWorkout(tpl, 20d + i * 2d, 10);
            }
            openProgressOf(DUMBBELL_BENCH);

            onView(withId(R.id.pr_history_title)).perform(scrollTo())
                    .check(matches(isDisplayed()));
            assertEquals("collapsed cap is 10 rows", 10, prHistoryCount());

            // Newest milestone (26 out. · 30 kg/halter) must appear at the top.
            String firstRowDetail = prHistoryDetailAt(0);
            assertTrue("expected newest date in top PR row, got: " + firstRowDetail,
                    firstRowDetail.contains("26 de out. de 2026"));
            boolean sawPerImplement = false;
            for (int i = 0; i < prHistoryCount(); i++) {
                if (prHistoryDetailAt(i).contains("kg/halter")) {
                    sawPerImplement = true;
                    break;
                }
            }
            assertTrue("expected per-implement label preserved in PR history", sawPerImplement);

            // Expand to view all milestones including the baseline on 21 de set.
            onView(withId(R.id.pr_history_toggle)).perform(scrollTo(), click());
            assertTrue("expanded PR history must show more than 10 rows", prHistoryCount() > 10);
            String lastRowBadge = prHistoryBadgeAt(prHistoryCount() - 1);
            assertEquals("Linha de base", lastRowBadge);

            // Narrowing session window must NOT shrink PR history.
            onView(withId(R.id.window_5)).perform(scrollTo(), click());
            assertTrue("PR history stays independent of window", prHistoryCount() > 10);
        }
    }

    @Test
    public void unweightedBodyweightExerciseHidesPrHistorySection() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            String tpl = saveTemplate("Treino Flexão", PUSH_UPS);
            performWorkout(tpl, null, 15);
            openProgressOf(PUSH_UPS);

            onView(withId(R.id.pr_history_title))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.pr_history_rows))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static int prHistoryCount() {
        AtomicReference<Integer> count = new AtomicReference<>(-1);
        onView(withId(R.id.pr_history_rows)).check((view, error) ->
                count.set(((ViewGroup) view).getChildCount()));
        return count.get();
    }

    private static String prHistoryDetailAt(int index) {
        AtomicReference<String> text = new AtomicReference<>();
        onView(withId(R.id.pr_history_rows)).check((view, error) -> {
            View row = ((ViewGroup) view).getChildAt(index);
            text.set(((TextView) row.findViewById(R.id.pr_history_detail)).getText().toString());
        });
        return text.get();
    }

    private static String prHistoryBadgeAt(int index) {
        AtomicReference<String> text = new AtomicReference<>();
        onView(withId(R.id.pr_history_rows)).check((view, error) -> {
            View row = ((ViewGroup) view).getChildAt(index);
            text.set(((TextView) row.findViewById(R.id.pr_history_badge)).getText().toString());
        });
        return text.get();
    }

    private static void startTemplateThroughUi(String templateName) {
        onView(withId(R.id.templateListFragment)).perform(click());
        onView(allOf(withId(R.id.button_more), hasSibling(withText(templateName))))
                .perform(click());
        onView(withText(R.string.session_start)).perform(click());
    }

    private static void finishCurrentWorkoutWithLoad(String weight, String reps) {
        onView(setRow(0, R.id.weight_input)).perform(replaceText(weight));
        onView(setRow(0, R.id.reps_input)).perform(replaceText(reps));
        onView(setRow(0, R.id.button_done)).perform(click());
        onView(withId(R.id.button_finish)).perform(click());
    }

    private static org.hamcrest.Matcher<View> setRow(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.list)), withParentIndex(index + 1))));
    }

    private static void openProgressOf(String exerciseName) {
        onView(withId(R.id.exerciseLibraryFragment)).perform(click());
        onView(withId(R.id.list))
                .perform(RecyclerViewActions.scrollTo(hasDescendant(withText(exerciseName))));
        onView(withText(exerciseName)).perform(click());
        onView(withId(R.id.open_progress)).perform(scrollTo(), click());
    }

    private static void aWeekLater() {
        ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                .advance(Duration.ofDays(7));
    }

    private static String saveTemplate(String name, String exerciseName) {
        AppContainer app = container();
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename(name);
        draft.addExercises(refsOf(app, exerciseName),
                new TemplateDefaults(1, RepRange.exactly(10), 20, 90));
        AtomicReference<String> id = new AtomicReference<>();
        app.templates.save(draft, id::set, PersonalRecordFlowTest::rethrow);
        return id.get();
    }

    private static void startTemplateFromId(String templateId) {
        AtomicReference<String> sessionId = new AtomicReference<>();
        container().activeSessions.startFromTemplate(templateId, sessionId::set,
                PersonalRecordFlowTest::rethrow);
    }

    private static void performWorkout(String templateId, Double kilos, int reps) {
        AppContainer app = container();
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId, sessionId::set,
                PersonalRecordFlowTest::rethrow);
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set,
                PersonalRecordFlowTest::rethrow);
        Weight weight = kilos == null ? null : Weight.of(kilos, WeightUnit.KILOGRAM);
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            app.activeSessions.confirmSet(sessionId.get(), set.id(),
                    new SetValues(weight, reps, null, null, null),
                    () -> { }, PersonalRecordFlowTest::rethrow);
        }
        app.activeSessions.finish(sessionId.get(), summary -> { },
                PersonalRecordFlowTest::rethrow);
    }

    private static AppContainer container() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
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
                        PersonalRecordFlowTest::rethrow);
                return refs.get();
            }
        }
        throw new AssertionError("Missing " + exerciseName);
    }

    private static void rethrow(Throwable error) {
        throw new AssertionError(error);
    }
}
