package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.hasSibling;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;

import android.graphics.Rect;
import android.view.View;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;

import io.github.thiagojosetj.gym.R;

/**
 * Smoke test on a real device (a Galaxy S24+ is the reference phone): the vertical slice that the
 * JVM tests also cover, but with the real SQLite, the real keyboard and the real Material widgets.
 *
 * <p>Run with: {@code ./gradlew :app:connectedDebugAndroidTest}
 *
 * <p>It writes to the debug app's own database (applicationId ends in {@code .debug}), and removes
 * the template it creates at the end, so running it twice is safe.
 */
@RunWith(AndroidJUnit4.class)
@LargeTest
public class DeviceSmokeTest {

    private static final String TEMPLATE_NAME = "Teste automático";
    /** Espresso does not wait for delayed messages (the search box is debounced) or for Room. */
    private static final long TIMEOUT_MS = 10_000;

    @Test
    public void createsATemplateWithOneExerciseAndRemovesIt() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // The bundled catalog is seeded on first launch. Unfiltered, RecyclerView virtualization
            // only inflates the top alphabetical items, so verify seeding via result_count (empty
            // state renders "Nenhum exercício encontrado", which does not contain "exercícios").
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            await(allOf(withId(R.id.result_count), withText(containsString("exercícios"))));

            onView(withId(R.id.templateListFragment)).perform(click());
            onView(withId(R.id.fab_new)).perform(click());
            onView(withId(R.id.name_input)).perform(replaceText(TEMPLATE_NAME), closeSoftKeyboard());
            onView(withId(R.id.button_add)).perform(click());

            onView(withId(R.id.search_input)).perform(replaceText("supino reto"), closeSoftKeyboard());
            await(withText("Supino reto com barra"));
            onView(withText("Supino reto com barra")).perform(click());
            onView(withText("Adicionar 1 exercício")).perform(click());

            // Default plan, then one edited rest period in the bottom sheet.
            await(withText("3 séries × 12 reps"));
            onView(withText("3 séries × 12 reps")).perform(click());
            awaitInDialog(withId(R.id.rest_input));
            onView(withId(R.id.rest_input)).inRoot(isDialog())
                    .perform(scrollIntoView(), replaceText("120"), closeSoftKeyboard());
            awaitInDialog(withId(R.id.button_apply));
            onView(withId(R.id.button_apply)).inRoot(isDialog()).perform(scrollIntoView(), click());

            // Wait for the bottom sheet dismiss animation and real keyboard hide transition to settle
            // so action_save is clicked only once the Activity window is focused and stable.
            awaitMainWindowReady(scenario);
            await(withText("descanso 2:00 min"));
            awaitMainWindowReady(scenario);

            awaitClick(allOf(withId(R.id.action_save), isCompletelyDisplayed(), isEnabled()));
            // Wait for views that only exist on TemplateListFragment after leaving the editor.
            await(withId(R.id.fab_new));
            await(withText("1 exercício · 3 séries"));
            onView(withText(TEMPLATE_NAME)).check(matches(isDisplayed()));

            // Clean up through the UI, which also exercises the delete confirmation.
            onView(allOf(withId(R.id.button_more), hasSibling(withText(TEMPLATE_NAME))))
                    .perform(click());
            await(withText(R.string.template_action_delete));
            onView(withText(R.string.template_action_delete)).perform(click());
            awaitInDialog(withText(R.string.action_delete));
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());
            awaitAbsent(withText(TEMPLATE_NAME));
        }
    }

    /**
     * Waits until the Activity window holds focus and the real IME is hidden for two consecutive
     * polls, avoiding clicks landing mid-transition after dismissing ExercisePlanSheet.
     */
    private static void awaitMainWindowReady(ActivityScenario<MainActivity> scenario) {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        int stablePolls = 0;
        boolean lastFocused = false;
        boolean lastImeUp = true;
        while (System.currentTimeMillis() < deadline) {
            AtomicBoolean focusedRef = new AtomicBoolean(false);
            AtomicBoolean imeUpRef = new AtomicBoolean(true);
            scenario.onActivity(activity -> {
                boolean focused = activity.hasWindowFocus();
                View decor = activity.getWindow().getDecorView();
                WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
                boolean imeUp = insets != null && (insets.isVisible(WindowInsetsCompat.Type.ime())
                        || insets.getInsets(WindowInsetsCompat.Type.ime()).bottom > 0);
                if (focused && imeUp) {
                    WindowInsetsControllerCompat controller =
                            WindowCompat.getInsetsController(activity.getWindow(), decor);
                    controller.hide(WindowInsetsCompat.Type.ime());
                }
                focusedRef.set(focused);
                imeUpRef.set(imeUp);
            });
            lastFocused = focusedRef.get();
            lastImeUp = imeUpRef.get();
            if (lastFocused && !lastImeUp) {
                stablePolls++;
                if (stablePolls >= 2) {
                    return;
                }
            } else {
                stablePolls = 0;
            }
            sleep();
        }
        throw new AssertionError(
                "MainActivity window never stabilized (focused=" + lastFocused + ", imeUp=" + lastImeUp + ")");
    }

    /** Waits for a view to show up, for the delays Espresso does not know about. */
    private static void await(Matcher<View> matcher) {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        AssertionError last = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(matcher).check(matches(isDisplayed()));
                return;
            } catch (AssertionError | RuntimeException e) {
                last = e instanceof AssertionError error ? error : new AssertionError(e);
                sleep();
            }
        }
        throw last == null ? new AssertionError("never appeared: " + matcher) : last;
    }

    private static void awaitInDialog(Matcher<View> matcher) {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        AssertionError last = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(matcher).inRoot(isDialog()).check(matches(isDisplayed()));
                return;
            } catch (AssertionError | RuntimeException e) {
                last = e instanceof AssertionError error ? error : new AssertionError(e);
                sleep();
            }
        }
        throw last == null ? new AssertionError("dialog view never appeared: " + matcher) : last;
    }

    private static void awaitClick(Matcher<View> matcher) {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        AssertionError last = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(matcher).perform(click());
                return;
            } catch (AssertionError | RuntimeException e) {
                last = e instanceof AssertionError error ? error : new AssertionError(e);
                sleep();
            }
        }
        throw last == null ? new AssertionError("never became clickable: " + matcher) : last;
    }

    private static void awaitAbsent(Matcher<View> matcher) {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        AssertionError last = null;
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(matcher).check(doesNotExist());
                return;
            } catch (AssertionError | RuntimeException e) {
                last = e instanceof AssertionError error ? error : new AssertionError(e);
                sleep();
            }
        }
        throw last == null ? new AssertionError("never disappeared: " + matcher) : last;
    }

    /**
     * Requests a view inside a NestedScrollView (like ExercisePlanSheet) to scroll into view,
     * since Espresso's built-in scrollTo() rejects NestedScrollView.
     */
    private static ViewAction scrollIntoView() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isAssignableFrom(View.class);
            }

            @Override
            public String getDescription() {
                return "scroll view into screen rectangle";
            }

            @Override
            public void perform(UiController uiController, View view) {
                view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true);
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    private static void sleep() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
