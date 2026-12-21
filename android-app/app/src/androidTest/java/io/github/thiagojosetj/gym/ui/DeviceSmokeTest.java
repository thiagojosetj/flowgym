package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.hasSibling;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;

import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.View;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;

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
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            // The bundled catalog is seeded on first launch. Unfiltered, RecyclerView virtualization
            // only inflates the top alphabetical items, so verify seeding via result_count (empty
            // state renders "Nenhum exercício encontrado", which does not contain "exercícios").
            onView(withId(R.id.exerciseLibraryFragment)).perform(click());
            await(allOf(withId(R.id.result_count), withText(containsString("exercícios"))));

            onView(withId(R.id.templateListFragment)).perform(click());
            await(withId(R.id.fab_new));
            onView(withId(R.id.fab_new)).perform(click());
            await(withId(R.id.name_input));
            onView(withId(R.id.name_input)).perform(replaceText(TEMPLATE_NAME), closeSoftKeyboard());
            awaitIme(R.id.name_input, false, false);
            onView(withId(R.id.button_add)).perform(click());

            await(withId(R.id.search_input));
            onView(withId(R.id.search_input)).perform(replaceText("supino reto"), closeSoftKeyboard());
            awaitIme(R.id.search_input, false, false);
            await(withText("Supino reto com barra"));
            onView(withText("Supino reto com barra")).perform(click());
            onView(withText("Adicionar 1 exercício")).perform(click());

            // Default plan, then one edited set with a technique.
            await(withText("3 séries × 12 reps"));
            onView(withText("3 séries × 12 reps")).perform(click());
            onView(withId(R.id.rest_input)).inRoot(isDialog()).perform(click());
            Configuration config = ApplicationProvider.getApplicationContext().getResources().getConfiguration();
            if (config.keyboard == Configuration.KEYBOARD_NOKEYS) {
                awaitIme(R.id.rest_input, true, true);
            }
            onView(withId(R.id.rest_input)).inRoot(isDialog()).perform(replaceText("120"), closeSoftKeyboard());
            awaitIme(R.id.rest_input, true, false);
            onView(withId(R.id.button_apply)).inRoot(isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.scrollTo(), click());
            await(withText("descanso 2:00 min"));
            awaitIme(R.id.action_save, false, false);

            onView(withId(R.id.action_save)).perform(click());
            // Wait for views that only exist on TemplateListFragment after leaving the editor.
            await(withId(R.id.fab_new));
            await(withText("1 exercício · 3 séries"));
            onView(withText(TEMPLATE_NAME)).check(matches(isDisplayed()));

            // Clean up through the UI, which also exercises the delete confirmation.
            onView(allOf(withId(R.id.button_more), hasSibling(withText(TEMPLATE_NAME))))
                    .perform(click());
            onView(withText(R.string.template_action_delete)).perform(click());
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());
            awaitAbsent(withText(TEMPLATE_NAME));
        }
    }

    /** Closing the real IME is asynchronous even after Espresso's close action returns. */
    private static void awaitIme(int viewId, boolean dialog, boolean visible) {
        long deadline = SystemClock.uptimeMillis() + TIMEOUT_MS;
        AssertionError last = null;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                var interaction = onView(withId(viewId));
                if (dialog) {
                    interaction = interaction.inRoot(isDialog());
                }
                interaction.check((view, missing) -> {
                    if (missing != null) {
                        throw missing;
                    }
                    WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(view);
                    if (insets == null || insets.isVisible(WindowInsetsCompat.Type.ime()) != visible) {
                        throw new AssertionError("Waiting for keyboard visible=" + visible + " or insets unavailable");
                    }
                });
                return;
            } catch (AssertionError | RuntimeException e) {
                last = new AssertionError(e);
                sleep();
            }
        }
        throw last == null ? new AssertionError("Keyboard visibility did not settle") : last;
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

    private static void sleep() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }
}
