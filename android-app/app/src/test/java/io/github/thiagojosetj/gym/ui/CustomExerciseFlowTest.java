package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.hasSibling;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.widget.ListAdapter;
import android.widget.ListView;

import com.google.android.material.appbar.MaterialToolbar;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.Espresso;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * End-to-end flows for user-created exercises (PRODUCT_SPEC LIB-06): create, search by alias,
 * inspect detail, pick in a template, edit, and delete with confirmation.
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class CustomExerciseFlowTest {

    private static final String CHEST_UPPER = "Peito · Peitoral superior (porção clavicular)";
    private static final String BACK_LATS = "Costas · Latíssimo do dorso";

    @Test
    public void createCustomExerciseAppearsInLibraryDetailAndTemplatePicker() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            createCustomExercise("Supino Svend", "svend press", CHEST_UPPER, "Tríceps", "Halteres",
                    true, true);

            // Search by alias in the library and verify the custom badge appears.
            onView(withId(R.id.search_input)).perform(replaceText("SVEND PRESS"));
            waitForSearchDebounce();
            onView(allOf(withId(R.id.custom_badge),
                    hasSibling(allOf(withId(R.id.name), withText("Supino Svend")))))
                    .check(matches(isDisplayed()));

            // Open detail and verify custom badge, muscles, equipment, and logging guidance.
            onView(withText("Supino Svend")).perform(click());
            onView(withId(R.id.custom_badge)).check(matches(isDisplayed()));
            onView(withId(R.id.primary_muscles)).check(matches(withText(CHEST_UPPER)));
            onView(withId(R.id.secondary_chips)).check(matches(hasDescendant(withText("Tríceps"))));
            onView(withId(R.id.equipment)).check(matches(withText("Halteres")));
            onView(withId(R.id.logging)).perform(scrollTo())
                    .check(matches(withText(allOf(
                            containsString("por halter"),
                            containsString("unilateral")))));

            // Return to the top-level tab, then use the custom exercise when building a new template.
            Espresso.pressBack();
            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.fab_new)).perform(click());
            onView(withId(R.id.name_input)).perform(replaceText("Peito custom"));
            onView(withId(R.id.button_add)).perform(click());
            onView(withId(R.id.search_input)).perform(replaceText("Supino Svend"));
            waitForSearchDebounce();
            onView(allOf(withId(R.id.name), withText("Supino Svend"))).perform(click());
            onView(withText("Adicionar 1 exercício")).perform(click());
            onView(withText("Supino Svend")).check(matches(isDisplayed()));
        }
    }

    @Test
    public void savingWithoutNameOrPrimaryMuscleShowsErrorsAndStaysOpen() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            onView(withId(R.id.fab_new_exercise)).perform(click());

            onView(withId(R.id.action_save)).perform(click());

            onView(withText(R.string.exercise_editor_error_name_blank))
                    .perform(scrollTo()).check(matches(isDisplayed()));
            onView(withId(R.id.primary_muscles_error))
                    .perform(scrollTo()).check(matches(allOf(
                            isDisplayed(),
                            withText(R.string.exercise_editor_error_no_primary))));
            onView(withId(R.id.name_input)).perform(scrollTo()).check(matches(isDisplayed()));
        }
    }

    @Test
    public void bodyweightAndDurationHideLoadBasisAndImplementCount() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            onView(withId(R.id.fab_new_exercise)).perform(click());

            onView(withId(R.id.load_basis_section))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));

            onView(withId(R.id.tracking_bodyweight_reps)).perform(scrollTo(), click());
            onView(withId(R.id.load_basis_section))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withId(R.id.tracking_duration)).perform(scrollTo(), click());
            onView(withId(R.id.load_basis_section))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withId(R.id.tracking_weight_reps)).perform(scrollTo(), click());
            onView(withId(R.id.load_basis_section))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.implement_count_section))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            onView(withId(R.id.load_basis_per_implement)).perform(scrollTo(), click());
            onView(withId(R.id.implement_count_section))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
        }
    }

    @Test
    public void editCustomExerciseUpdatesDetailAndLibrary() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            createCustomExercise("Remada baixa especial", null, CHEST_UPPER, null, null,
                    false, false);

            onView(withId(R.id.search_input)).perform(replaceText("Remada baixa especial"));
            waitForSearchDebounce();
            onView(allOf(withId(R.id.name), withText("Remada baixa especial"))).perform(click());

            onView(withId(R.id.action_edit)).perform(click());
            onView(withId(R.id.name_input)).perform(replaceText("Remada alta na corda"));
            onView(withId(R.id.button_pick_primary)).perform(scrollTo(), click());
            pickDialogOption(CHEST_UPPER);
            pickDialogOption(BACK_LATS);
            onView(withText(R.string.action_apply)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.action_save)).perform(click());

            // Back on detail: refreshed immediately without re-opening the screen.
            onView(withId(R.id.name)).check(matches(withText("Remada alta na corda")));
            onView(withId(R.id.primary_muscles)).check(matches(withText(BACK_LATS)));
        }
    }

    @Test
    public void deleteCustomExerciseRemovesItFromLibraryAfterConfirmation() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            createCustomExercise("Agachamento Zercher", null, "Quadríceps", null, null,
                    false, false);

            onView(withId(R.id.search_input)).perform(replaceText("Zercher"));
            waitForSearchDebounce();
            onView(withText("Agachamento Zercher")).perform(click());

            openActionBarOverflowOrOptionsMenu(ApplicationProvider.getApplicationContext());
            onView(withText(R.string.action_delete)).perform(click());
            onView(withText(containsString("Agachamento Zercher")))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());

            onView(withText(R.string.library_result_none)).check(matches(isDisplayed()));
        }
    }

    @Test
    public void systemExerciseDoesNotOfferEditOrDelete() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            onView(withId(R.id.search_input)).perform(replaceText("Supino reto com barra"));
            waitForSearchDebounce();
            onView(allOf(withId(R.id.name), withText("Supino reto com barra"))).perform(click());

            onView(withId(R.id.custom_badge))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.action_edit)).check(doesNotExist());
            scenario.onActivity(activity -> {
                MaterialToolbar toolbar = activity.findViewById(R.id.toolbar);
                MenuItem deleteItem = toolbar.getMenu().findItem(R.id.action_delete);
                assertNotNull(deleteItem);
                assertFalse(deleteItem.isVisible());
            });
        }
    }

    @Test
    public void pickerModeHidesNewExerciseFab() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.fab_new)).perform(click());
            onView(withId(R.id.button_add)).perform(click());

            onView(withId(R.id.fab_new_exercise))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }

    @Test
    public void typingTrailingSpacesAndNewlinesIsPreservedWhileTyping() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            onView(withId(R.id.fab_new_exercise)).perform(click());

            onView(withId(R.id.name_input)).perform(typeText("Supino "), typeText("reto"));
            onView(withId(R.id.name_input)).check(matches(withText("Supino reto")));

            onView(withId(R.id.instructions_input)).perform(scrollTo(),
                    typeText("Passo 1\n"), typeText("Passo 2"));
            onView(withId(R.id.instructions_input)).check(matches(withText("Passo 1\nPasso 2")));
        }
    }

    @Test
    public void deletingSelectedExerciseFromPickerDetailClearsStaleSelection() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            createCustomExercise("Rosca Zottman", null, "Bíceps", null, null, false, false);

            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.fab_new)).perform(click());
            onView(withId(R.id.button_add)).perform(click());

            onView(withId(R.id.search_input)).perform(replaceText("Zottman"));
            waitForSearchDebounce();
            onView(allOf(withId(R.id.name), withText("Rosca Zottman"))).perform(click());
            onView(withId(R.id.button_add_selected)).check(matches(allOf(
                    isEnabled(), withText("Adicionar 1 exercício"))));

            onView(allOf(withId(R.id.button_info),
                    hasSibling(hasDescendant(allOf(withId(R.id.name), withText("Rosca Zottman"))))))
                    .perform(click());
            openActionBarOverflowOrOptionsMenu(ApplicationProvider.getApplicationContext());
            onView(withText(R.string.action_delete)).perform(click());
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());

            onView(withId(R.id.button_add_selected)).check(matches(allOf(
                    not(isEnabled()), withText(R.string.editor_add_exercises))));
        }
    }

    private static void createCustomExercise(String name, String aliases, String primaryMuscle,
                                             String secondaryMuscle, String equipment,
                                             boolean perImplement, boolean unilateral) {
        onView(withId(R.id.exerciseLibraryFragment)).perform(click());
        onView(withId(R.id.fab_new_exercise)).perform(click());
        onView(withId(R.id.name_input)).perform(replaceText(name));
        if (aliases != null) {
            onView(withId(R.id.aliases_input)).perform(replaceText(aliases));
        }
        onView(withId(R.id.button_pick_primary)).perform(scrollTo(), click());
        pickDialogOption(primaryMuscle);
        onView(withText(R.string.action_apply)).inRoot(isDialog()).perform(click());
        if (secondaryMuscle != null) {
            onView(withId(R.id.button_pick_secondary)).perform(scrollTo(), click());
            pickDialogOption(secondaryMuscle);
            onView(withText(R.string.action_apply)).inRoot(isDialog()).perform(click());
        }
        if (equipment != null) {
            onView(withId(R.id.button_pick_equipment)).perform(scrollTo(), click());
            pickDialogOption(equipment);
            onView(withText(R.string.action_apply)).inRoot(isDialog()).perform(click());
        }
        if (perImplement) {
            onView(withId(R.id.load_basis_per_implement)).perform(scrollTo(), click());
            onView(withId(R.id.implement_count_two)).perform(scrollTo(), click());
        }
        if (unilateral) {
            onView(withId(R.id.laterality_unilateral)).perform(scrollTo(), click());
        }
        onView(withId(R.id.action_save)).perform(click());
    }

    private static void pickDialogOption(String label) {
        onView(isAssignableFrom(ListView.class)).inRoot(isDialog()).perform(new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isAssignableFrom(ListView.class);
            }

            @Override
            public String getDescription() {
                return "scroll dialog list to " + label;
            }

            @Override
            public void perform(UiController uiController, View view) {
                ListView listView = (ListView) view;
                ListAdapter adapter = listView.getAdapter();
                for (int i = 0; i < adapter.getCount(); i++) {
                    if (label.equals(String.valueOf(adapter.getItem(i)))) {
                        listView.setSelection(i);
                        uiController.loopMainThreadUntilIdle();
                        return;
                    }
                }
                throw new AssertionError("Dialog option not found: " + label);
            }
        });
        onView(withText(label)).inRoot(isDialog()).perform(click());
    }

    private static void waitForSearchDebounce() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
    }
}
