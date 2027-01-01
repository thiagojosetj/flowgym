package io.github.thiagojosetj.gym.ui.library;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.LinearLayout;

import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.library.CustomExerciseDraft;
import io.github.thiagojosetj.gym.domain.library.ExerciseDetail;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.ui.MainActivity;

/** The catalog identity, never the display name, selects the motion illustration. */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class ExerciseDetailMotionTest {
    @Test
    public void catalogShowsOrderedCaptionsButCustomWithSameNameDoesNot() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        AppContainer container = app.container();
        String catalogId = null;
        for (ExerciseSummary item : LiveDataTestUtil.getOrAwaitValue(
                container.exercises.observeLibrary(ExerciseFilter.none()))) {
            if (!item.custom() && item.name().equals("Supino reto com barra")) {
                catalogId = item.id();
                break;
            }
        }
        assertNotNull(catalogId);
        ExerciseDetail catalog = detail(container, catalogId);
        assertEquals("barbell_bench_press", catalog.catalogCode());

        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(container.ids);
        draft.rename(catalog.name());
        draft.setPrimaryMuscles(Collections.singletonList(catalog.primaryMuscles().get(0).muscleId()));
        AtomicReference<String> customId = new AtomicReference<>();
        container.exercises.save(draft, customId::set, error -> { throw new AssertionError(error); });
        assertNotNull(customId.get());
        ExerciseDetail custom = detail(container, customId.get());
        assertEquals(catalog.name(), custom.name());
        assertNull(custom.catalogCode());

        String[] captions = app.getResources().getStringArray(R.array.motion_barbell_bench_press);
        assertEquals(2, captions.length);
        assertNotEquals(captions[0], captions[1]);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            open(scenario, catalogId);
            onView(withId(R.id.motion_section)).check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.motion_first_caption)).check(matches(allOf(
                    withEffectiveVisibility(Visibility.VISIBLE), withText(captions[0]))));
            onView(withId(R.id.motion_second_caption)).check(matches(allOf(
                    withEffectiveVisibility(Visibility.VISIBLE), withText(captions[1]))));
            scenario.onActivity(activity -> {
                LinearLayout positions = activity.findViewById(R.id.motion_positions);
                assertEquals(LinearLayout.HORIZONTAL, positions.getOrientation());
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                        activity.findViewById(R.id.motion_first).getImportantForAccessibility());
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                        activity.findViewById(R.id.motion_second).getImportantForAccessibility());
                assertTrue(activity.findViewById(R.id.motion_title).isAccessibilityHeading());
                assertNotNull(positions.getChildAt(0).findViewById(R.id.motion_first_caption));
                assertNotNull(positions.getChildAt(2).findViewById(R.id.motion_second_caption));
                NavHostFragment host = (NavHostFragment) activity.getSupportFragmentManager()
                        .findFragmentById(R.id.nav_host);
                host.getNavController().popBackStack();
                host.getNavController().navigate(R.id.exerciseDetailFragment,
                        ExerciseDetailFragment.args(customId.get()));
            });
            onView(withId(R.id.motion_section)).check(matches(withEffectiveVisibility(Visibility.GONE)));
        }
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h640dp")
    public void positionsStackOnNarrowScreens() throws Exception {
        assertStacked();
    }

    @Test
    public void positionsStackWithLargeTextAtNormalPhoneWidth() throws Exception {
        float original = RuntimeEnvironment.getFontScale();
        try {
            RuntimeEnvironment.setFontScale(1.5f);
            assertStacked();
        } finally {
            RuntimeEnvironment.setFontScale(original);
        }
    }

    private static void assertStacked() throws Exception {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        String catalogId = null;
        for (ExerciseSummary item : LiveDataTestUtil.getOrAwaitValue(
                app.container().exercises.observeLibrary(ExerciseFilter.none()))) {
            if (!item.custom() && item.name().equals("Supino reto com barra")) {
                catalogId = item.id();
                break;
            }
        }
        assertNotNull(catalogId);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            open(scenario, catalogId);
            scenario.onActivity(activity -> {
                LinearLayout positions = activity.findViewById(R.id.motion_positions);
                assertNotNull(positions);
                assertEquals(LinearLayout.VERTICAL, positions.getOrientation());
            });
        }
    }

    private static ExerciseDetail detail(AppContainer app, String id) {
        AtomicReference<ExerciseDetail> result = new AtomicReference<>();
        app.exercises.loadDetail(id, result::set, error -> { throw new AssertionError(error); });
        assertNotNull(result.get());
        return result.get();
    }

    private static void open(ActivityScenario<MainActivity> scenario, String id) {
        scenario.onActivity(activity -> {
            NavHostFragment host = (NavHostFragment) activity.getSupportFragmentManager()
                    .findFragmentById(R.id.nav_host);
            assertNotNull(host);
            host.getNavController().navigate(R.id.exerciseDetailFragment, ExerciseDetailFragment.args(id));
        });
    }
}
