package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import android.view.View;
import android.widget.Spinner;
import org.hamcrest.Matcher;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.routine.*;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;
import io.github.thiagojosetj.gym.ui.common.Today;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class RoutineFlowTest {
    private static List<ExerciseRef> seedRoutine(AppContainer c) throws Exception {
        List<ExerciseSummary> library = LiveDataTestUtil.getOrAwaitValue(c.exercises.observeLibrary(ExerciseFilter.none()));
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        c.exercises.loadRefs(Collections.singletonList(library.get(0).id()), refs::set, e -> { throw new AssertionError(e); });
        TemplateDraft draft = TemplateDraft.newTemplate(c.ids);
        draft.rename("Treino A");
        draft.addExercises(refs.get(), new TemplateDefaults(3, RepRange.exactly(10),
                TemplateDefaults.DEFAULT_DURATION_SECONDS, 90));
        AtomicReference<String> template = new AtomicReference<>();
        c.templates.save(draft, template::set, e -> { throw new AssertionError(e); });
        LocalDate today = Today.of(c.clock, c.currentZone());
        List<RoutineSlot> slots = new ArrayList<>();
        for (int i = 0; i < 7; i++) slots.add(RoutineSlot.workout(i, template.get(), "Treino A"));
        c.routines.save(new Routine("first", "Primeira", RoutineKind.WEEKLY, today, slots),
                new WeeklyGoal("goal", 4, today, null), new RoutineReminderConfig(false, LocalTime.of(9, 0), 0),
                () -> {}, e -> { throw new AssertionError(e); });
        return refs.get();
    }

    @Test public void invalidationWhileEditingKeepsTheDraftUntilThePlanCanBeReadAgain() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            TestGymApplication app = ApplicationProvider.getApplicationContext();
            AppContainer c = app.container();
            seedRoutine(c);
            onView(withId(R.id.open_routine)).perform(scrollTo(), click());
            onView(withText(R.string.rt_create_new)).perform(scrollTo(), click());
            onView(withText(R.string.rt_weekly_fixed)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.routine_editor_name)).inRoot(isDialog()).perform(replaceText("Rascunho"));
            onView(withId(R.id.routine_first_slot)).inRoot(isDialog()).perform(selectWorkout("Treino A"));

            var sql = c.database.getOpenHelper().getWritableDatabase();
            c.database.runInTransaction(() -> sql.execSQL("UPDATE routine SET reminder_time = '25:00'"));
            onView(withText(R.string.rt_save)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.routine_editor_name)).inRoot(isDialog()).check(matches(withText("Rascunho")));
            onView(withId(R.id.routine_editor_name)).inRoot(isDialog()).check(matches(
                    androidx.test.espresso.matcher.ViewMatchers.hasErrorText(app.getString(R.string.routine_read_failed))));

            c.database.runInTransaction(() -> sql.execSQL("UPDATE routine SET reminder_time = '09:00'"));
            assertEquals("Primeira", c.routines.readSnapshot().routine().name());
            onView(withText(R.string.rt_save)).inRoot(isDialog()).perform(click());
            assertEquals("Rascunho", c.routines.readSnapshot().routine().name());
        }
    }

    @Test public void replacingRoutineAndChangingOnlyReminderPreservesGoal() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            TestGymApplication app = ApplicationProvider.getApplicationContext();
            AppContainer c = app.container();
            List<ExerciseRef> refs = seedRoutine(c);
            LocalDate today = Today.of(c.clock, c.currentZone());
            onView(withId(R.id.open_routine)).perform(scrollTo(), click());
            onView(withText("Criar nova rotina")).perform(scrollTo(), click());
            onView(withText("Semanal fixa")).inRoot(isDialog()).perform(click());
            onView(withId(R.id.routine_editor_name)).inRoot(isDialog()).perform(replaceText("Segunda"));
            onView(withId(R.id.routine_first_slot)).inRoot(isDialog()).perform(selectWorkout("Treino A"));
            onView(withText("Salvar")).inRoot(isDialog()).perform(click());
            assertEquals("Segunda", c.routines.readSnapshot().routine().name());
            assertEquals("goal", c.routines.readSnapshot().goal().id());
            onView(withText("Meta e lembretes")).perform(scrollTo(), click());
            onView(withId(R.id.routine_reminder_enabled)).inRoot(isDialog()).perform(click());
            onView(withText("Salvar")).inRoot(isDialog()).perform(click());
            assertTrue(c.routines.readSnapshot().reminder().enabled());
            assertEquals("goal", c.routines.readSnapshot().goal().id());

            TemplateDraft other = TemplateDraft.newTemplate(c.ids);
            other.rename("Treino B");
            other.addExercises(refs, new TemplateDefaults(3, RepRange.exactly(10),
                    TemplateDefaults.DEFAULT_DURATION_SECONDS, 90));
            c.templates.save(other, id -> {}, e -> { throw new AssertionError(e); });
            onView(withText("Treino extra")).perform(scrollTo(), click());
            onView(withText("Treino B")).inRoot(isDialog()).perform(click());
            onView(withText("Iniciar")).inRoot(isDialog()).perform(click());
            String sessionId = LiveDataTestUtil.getOrAwaitValue(c.activeSessions.observeActiveHeader()).id();
            AtomicReference<ActiveSession> active = new AtomicReference<>();
            c.activeSessions.loadSession(sessionId, active::set, e -> { throw new AssertionError(e); });
            String setId = active.get().exercises().get(0).sets().get(0).id();
            c.activeSessions.confirmSet(sessionId, setId,
                    new SetValues(Weight.of(40, WeightUnit.KILOGRAM), 10, null, null, null),
                    () -> {}, e -> { throw new AssertionError(e); });
            c.activeSessions.finish(sessionId, summary -> {}, e -> { throw new AssertionError(e); });
            var snapshot = c.routines.readSnapshot();
            assertEquals(PlannedDay.DayStatus.PENDING, RoutineEngine.dayAt(snapshot.routine(),
                    snapshot.adjustments(), snapshot.sessions(), today, today).status());
        }
    }

    private static ViewAction selectWorkout(String name) {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() {
                return androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(Spinner.class);
            }
            @Override public String getDescription() { return "Selecionar treino no dia"; }
            @Override public void perform(UiController controller, View view) {
                Spinner spinner = (Spinner) view;
                for (int i = 0; i < spinner.getCount(); i++) {
                    if (name.equals(spinner.getItemAtPosition(i))) {
                        spinner.setSelection(i);
                        controller.loopMainThreadUntilIdle();
                        return;
                    }
                }
                throw new AssertionError("Treino ausente: " + name);
            }
        };
    }
    @Test public void skipRequiresPreviewAndConfirmation() throws Exception {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            TestGymApplication app = ApplicationProvider.getApplicationContext();
            AppContainer c = app.container();
            List<ExerciseSummary> library = LiveDataTestUtil.getOrAwaitValue(c.exercises.observeLibrary(ExerciseFilter.none()));
            AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
            c.exercises.loadRefs(Collections.singletonList(library.get(0).id()), refs::set, e -> { throw new AssertionError(e); });
            TemplateDraft draft = TemplateDraft.newTemplate(c.ids);
            draft.rename("Treino A");
            draft.addExercises(refs.get(), new TemplateDefaults(3, RepRange.exactly(10),
                    TemplateDefaults.DEFAULT_DURATION_SECONDS, 90));
            AtomicReference<String> template = new AtomicReference<>();
            c.templates.save(draft, template::set, e -> { throw new AssertionError(e); });
            assertNotNull(template.get());
            LocalDate today = Today.of(c.clock, c.zone);
            List<RoutineSlot> slots = new ArrayList<>();
            for (int i = 0; i < 7; i++) slots.add(RoutineSlot.workout(i, template.get(), "Treino A"));
            onView(withId(R.id.home_next_routine)).check(matches(withText(R.string.home_next_workout_empty)));
            Routine r = new Routine("routine-test", "Semana", RoutineKind.WEEKLY, today, slots);
            c.routines.save(r, new WeeklyGoal("goal-test", 4, today, null),
                    new RoutineReminderConfig(false, LocalTime.of(9, 0), 0),
                    () -> {}, e -> { throw new AssertionError(e); });
            onView(withId(R.id.home_next_routine)).check(matches(withText(
                    org.hamcrest.Matchers.containsString("Treino A"))));
            onView(withText(R.string.home_next_workout_empty))
                    .check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            onView(withId(R.id.home_start_routine)).check(matches(isDisplayed()));
            onView(withId(R.id.open_routine)).perform(scrollTo(), click());
            onView(withText("Pular treino de hoje")).perform(scrollTo(), click());
            onView(withText("Prévia dos próximos 7 dias")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(android.R.string.cancel)).inRoot(isDialog()).perform(click());
            onView(withText("Pular treino de hoje")).perform(scrollTo(), click());
            onView(withText("Confirmar")).inRoot(isDialog()).perform(click());
            onView(withText("Pular treino de hoje")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
        }
    }
}
