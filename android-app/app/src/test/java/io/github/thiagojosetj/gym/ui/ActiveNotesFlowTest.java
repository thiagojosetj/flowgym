package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ActiveNotesFlowTest {
    @Test public void notesAreScopedToTheirExerciseOrSetAndCanBeRemoved() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            ActiveWorkoutFlowTest flow = new ActiveWorkoutFlowTest();
            flow.createTemplate("Push A", "Supino reto com barra");
            flow.startWorkout();
            onView(withId(R.id.active_note_exercise_button)).perform(click());
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).perform(replaceText("Banco baixo"));
            ignored.recreate();
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).check(matches(withText("Banco baixo")));
            onView(withText(R.string.active_note_save)).inRoot(isDialog()).perform(click());
            onView(withContentDescription("Observação da série 1")).perform(click());
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).check(matches(withText("")));
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).perform(replaceText("Sem dor"));
            onView(withText(R.string.active_note_save)).inRoot(isDialog()).perform(click());
            onView(withContentDescription("Observação da série 2")).perform(click());
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).check(matches(withText("")));
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click());
            onView(withText("Nota deste treino · Sem dor")).check(matches(isDisplayed()));
            onView(withContentDescription("Observação da série 1")).perform(click());
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).check(matches(withText("Sem dor")));
            onView(withText(R.string.active_note_remove)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.active_note_remove)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.active_note_exercise_button)).perform(click());
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).check(matches(withText("Banco baixo")));
        }
    }
    @Test public void finishedHistoryKeepsPlanExerciseAndSetNotesSeparate() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            ActiveWorkoutFlowTest flow = new ActiveWorkoutFlowTest();
            flow.createTemplate("Push A", "Supino reto com barra");
            onView(withText("Push A")).perform(click());
            onView(withText("3 séries × 12 reps")).perform(click());
            onView(withId(R.id.notes_input)).inRoot(isDialog()).perform(scrollTo(), replaceText("Banco baixo"));
            onView(withId(R.id.button_apply)).inRoot(isDialog()).perform(scrollTo(), click());
            onView(withId(R.id.action_save)).perform(click());
            flow.startWorkout();
            onView(withId(R.id.active_note_exercise_button)).perform(click());
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).perform(replaceText("Boa amplitude"));
            onView(withText(R.string.active_note_save)).inRoot(isDialog()).perform(click());
            onView(withContentDescription("Observação da série 1")).perform(click());
            onView(withId(R.id.active_note_input)).inRoot(isDialog()).perform(replaceText("Sem dor"));
            onView(withText(R.string.active_note_save)).inRoot(isDialog()).perform(click());
            onView(ActiveWorkoutFlowTest.setRow(0, R.id.weight_input)).perform(replaceText("40"));
            onView(ActiveWorkoutFlowTest.setRow(0, R.id.reps_input)).perform(replaceText("10"));
            onView(ActiveWorkoutFlowTest.setRow(0, R.id.button_done)).perform(click());
            onView(withId(R.id.button_finish)).perform(click());
            onView(withText(R.string.finish_confirm)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.summary_close)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.historyListFragment)).perform(click());
            onView(withText("Push A")).perform(click());
            for (String note : new String[]{"Observação do plano: Banco baixo",
                    "Observação do exercício neste treino: Boa amplitude", "Observação da série: Sem dor"}) {
                onView(withId(R.id.list)).perform(RecyclerViewActions.scrollTo(hasDescendant(withText(note))));
                onView(withText(note)).check(matches(isDisplayed()));
            }
        }
    }

}
