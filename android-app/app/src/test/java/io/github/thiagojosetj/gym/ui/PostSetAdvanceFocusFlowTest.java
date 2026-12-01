package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.technique.TechniqueCatalog;
import io.github.thiagojosetj.gym.domain.template.ExercisePlanUpdate;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.ui.session.ActiveSessionFragment;
import io.github.thiagojosetj.gym.ui.session.ActiveSessionViewModel;

/**
 * Verifies post-set focus advance gating: it fires only on successful set/segment confirmation and
 * respects {@code AppSettings.postSetAdvanceFocus()} (PRODUCT_SPEC §16).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class PostSetAdvanceFocusFlowTest {

    private static final String BENCH = "Supino reto com barra";

    @Test
    public void confirmedSetEventFiresOnlyOnValidConfirmationNotOnPerSideRejection() {
        String sessionId = createActiveSession(unilateralExerciseName(), 3, true);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.banner_action)).perform(click());

            AtomicReference<String> firstSetId = new AtomicReference<>();
            scenario.onActivity(activity -> {
                ActiveSessionFragment fragment = activeFragment(activity);
                ActiveSessionViewModel vm = new ViewModelProvider(fragment)
                        .get(ActiveSessionViewModel.class);
                ActiveSession session = vm.session().getValue();
                assertNotNull(session);
                firstSetId.set(session.exercises().get(0).sets().get(0).id());

                // Half-filled PER_SIDE set must fail validation and NOT trigger post-set advance.
                vm.onRepsLeftTyped(firstSetId.get(), "10");
                vm.confirmSet(firstSetId.get());
                assertNull("rejected set must not emit confirmedSet", vm.confirmedSet().getValue());

                // Filling right side and confirming emits the confirmed set id.
                vm.onRepsRightTyped(firstSetId.get(), "10");
                vm.confirmSet(firstSetId.get());
                assertNotNull("valid confirmation must emit confirmedSet",
                        vm.confirmedSet().getValue());
                assertEquals(firstSetId.get(), vm.confirmedSet().getValue().peek());
            });
        }
    }

    @Test
    public void smoothScrollRunsWhenSettingIsOnAndIsSkippedWhenOff() {
        // 15 sets ensures later pending sets sit off-screen; confirming set 0 when sets 1..11 are
        // already completed jumps to set 12 only when postSetAdvanceFocus is ON.
        String sessionId = createActiveSession(BENCH, 15, false);
        AppContainer app = container();
        ActiveSession loaded = loadSession(app, sessionId);
        List<LoggedSet> sets = loaded.exercises().get(0).sets();
        for (int i = 1; i <= 11; i++) {
            confirmEmptySet(app, sessionId, sets.get(i).id());
        }

        app.settings.setPostSetAdvanceFocus(false);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.banner_action)).perform(click());

            AtomicInteger callsWhenOff = new AtomicInteger();
            scenario.onActivity(activity -> {
                ActiveSessionFragment fragment = activeFragment(activity);
                RecyclerView rv = fragment.requireView().findViewById(R.id.list);
                RecyclerView.LayoutManager lm = rv.getLayoutManager();
                assertNotNull(lm);
                int beforeOffset = rv.computeVerticalScrollOffset();
                ActiveSessionViewModel vm = new ViewModelProvider(fragment)
                        .get(ActiveSessionViewModel.class);
                vm.confirmSet(sets.get(0).id());
                if (lm.isSmoothScrolling()) {
                    callsWhenOff.incrementAndGet();
                }
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
                if (lm.isSmoothScrolling() || rv.computeVerticalScrollOffset() != beforeOffset) {
                    callsWhenOff.incrementAndGet();
                }
            });
            assertEquals("disabling postSetAdvanceFocus must prevent auto-scroll on confirm",
                    0, callsWhenOff.get());

            // Now enable postSetAdvanceFocus and confirm set 12 -> targets pending set 13 (off-screen).
            app.settings.setPostSetAdvanceFocus(true);
            shadowOf(Looper.getMainLooper()).idle();

            AtomicBoolean scrolledWhenOn = new AtomicBoolean();
            scenario.onActivity(activity -> {
                ActiveSessionFragment fragment = activeFragment(activity);
                RecyclerView rv = fragment.requireView().findViewById(R.id.list);
                RecyclerView.LayoutManager lm = rv.getLayoutManager();
                assertNotNull(lm);
                ActiveSessionViewModel vm = new ViewModelProvider(fragment)
                        .get(ActiveSessionViewModel.class);
                vm.confirmSet(sets.get(12).id());
                if (lm.isSmoothScrolling() || rv.computeVerticalScrollOffset() > 0) {
                    scrolledWhenOn.set(true);
                }
            });
            assertTrue("enabling postSetAdvanceFocus must start smooth scroll to next pending set",
                    scrolledWhenOn.get());
        }
    }

    // ------------------------------------------------------------------ helpers

    private static ActiveSessionFragment activeFragment(MainActivity activity) {
        Fragment host = activity.getSupportFragmentManager().findFragmentById(R.id.nav_host);
        assertNotNull(host);
        for (Fragment child : host.getChildFragmentManager().getFragments()) {
            if (child instanceof ActiveSessionFragment active) {
                return active;
            }
        }
        throw new AssertionError("ActiveSessionFragment not found");
    }

    private static String createActiveSession(String exerciseName, int sets, boolean perSide) {
        AppContainer app = container();
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename("Treino Foco");
        draft.addExercises(refsOf(app, exerciseName),
                new TemplateDefaults(sets, RepRange.exactly(10),
                        TemplateDefaults.DEFAULT_DURATION_SECONDS, 0));
        if (perSide) {
            List<ExercisePlanUpdate.Error> errors = draft.updateExercisePlan(
                    draft.exercises().get(0).id(),
                    ExercisePlanUpdate.uniform(
                            sets, RepRange.exactly(10), null, null, 0, null, SideMode.PER_SIDE),
                    TechniqueCatalog.empty());
            assertTrue("expected perSide update to succeed: " + errors, errors.isEmpty());
        }
        AtomicReference<String> templateId = new AtomicReference<>();
        app.templates.save(draft, templateId::set, PostSetAdvanceFocusFlowTest::rethrow);
        assertNotNull(templateId.get());

        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId.get(), sessionId::set,
                PostSetAdvanceFocusFlowTest::rethrow);
        assertNotNull(sessionId.get());
        return sessionId.get();
    }

    private static ActiveSession loadSession(AppContainer app, String sessionId) {
        AtomicReference<ActiveSession> ref = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId, ref::set, PostSetAdvanceFocusFlowTest::rethrow);
        assertNotNull(ref.get());
        return ref.get();
    }

    private static void confirmEmptySet(AppContainer app, String sessionId, String setId) {
        app.activeSessions.confirmSet(sessionId, setId,
                SetValues.EMPTY,
                () -> { }, PostSetAdvanceFocusFlowTest::rethrow);
    }

    private static String unilateralExerciseName() {
        AppContainer app = container();
        List<ExerciseSummary> library;
        try {
            library = LiveDataTestUtil.getOrAwaitValue(
                    app.exercises.observeLibrary(ExerciseFilter.none()));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        List<String> ids = new ArrayList<>(library.size());
        for (ExerciseSummary summary : library) {
            ids.add(summary.id());
        }
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(ids, refs::set, PostSetAdvanceFocusFlowTest::rethrow);
        for (ExerciseRef ref : refs.get()) {
            if (ref.laterality() == Laterality.UNILATERAL && ref.trackingType().usesReps()) {
                return ref.name();
            }
        }
        throw new AssertionError("No unilateral rep-based exercise in catalog");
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
                        PostSetAdvanceFocusFlowTest::rethrow);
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
