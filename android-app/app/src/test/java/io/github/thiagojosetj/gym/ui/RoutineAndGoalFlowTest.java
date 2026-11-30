package io.github.thiagojosetj.gym.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.hasChildCount;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isChecked;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withParent;
import static androidx.test.espresso.matcher.ViewMatchers.withParentIndex;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertTrue;

import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.GymApplication;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.local.row.RoutineSessionRow;
import io.github.thiagojosetj.gym.domain.library.ExerciseFilter;
import io.github.thiagojosetj.gym.domain.library.ExerciseSummary;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.routine.RoutineReminderConfig;
import io.github.thiagojosetj.gym.domain.routine.RoutineSlot;
import io.github.thiagojosetj.gym.domain.session.ActiveSession;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SetValues;
import io.github.thiagojosetj.gym.domain.template.ExerciseRef;
import io.github.thiagojosetj.gym.domain.template.TemplateDefaults;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

/**
 * End-to-end UI tests for Phase 6: weekly and cyclic routines, reminders, Home "Next workout"
 * actions with mandatory before/after schedule previews, separated Consistency vs Adherence
 * metrics, weekly frequency goals, and UTC date-picker conversion (ROU-01..ROU-05).
 */
@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class RoutineAndGoalFlowTest {

    private static final RoutineReminderConfig REMINDER_OFF =
            new RoutineReminderConfig(false, LocalTime.of(7, 30), 15);

    @Test
    public void createWeeklyAndCyclicRoutinesAndManageActivationReminderAndDelete() {
        saveTwoTemplates();

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.next_workout_empty))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.button_manage_routines))
                    .check(matches(withText(R.string.home_routine_setup)));

            onView(withId(R.id.button_manage_routines)).perform(click());
            onView(withId(R.id.empty_container))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));

            // Create fixed weekly routine (ROU-01) with reminder enabled (ROU-04).
            onView(withId(R.id.fab_new_routine)).perform(click());
            onView(withId(R.id.kind_weekly)).check(matches(isChecked()));
            onView(withId(R.id.slots_container)).check(matches(hasChildCount(7)));
            onView(withId(R.id.name_input)).perform(replaceText("ABC Semanal"));

            pickSlotTemplate(0, "Push A");
            pickSlotTemplate(2, "Pull B");

            onView(withId(R.id.switch_reminder)).perform(scrollTo(), click());
            onView(withId(R.id.reminder_time_input)).perform(scrollTo(), replaceText("06:45"));
            onView(withId(R.id.reminder_lead_input)).perform(scrollTo(), replaceText("30"));
            onView(withId(R.id.button_save_routine)).perform(scrollTo(), click());

            // Verify list displays active badge + configured reminder.
            onView(withText("ABC Semanal")).check(matches(isDisplayed()));
            onView(allOf(withId(R.id.routine_active_badge),
                    isDescendantOfA(routineCard("ABC Semanal"))))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(allOf(withId(R.id.routine_reminder),
                    isDescendantOfA(routineCard("ABC Semanal"))))
                    .check(matches(withText("Lembrete às 06:45 (30 min antes)")));

            // Verify Home reflects the active fixed weekly routine.
            pressBack();
            onView(withId(R.id.next_workout_routine_meta))
                    .check(matches(withText("ABC Semanal · Semanal fixa")));
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Push A (pendente)")));
            onView(withId(R.id.button_manage_routines))
                    .check(matches(withText(R.string.home_routine_manage)));

            // Create cyclic N-day routine (ROU-02): default 3 days -> +1 day (4) -> -1 day (3).
            onView(withId(R.id.button_manage_routines)).perform(click());
            onView(withId(R.id.fab_new_routine)).perform(click());
            onView(withId(R.id.name_input)).perform(replaceText("Ciclo 3D"));
            onView(withId(R.id.kind_cycle)).perform(scrollTo(), click());
            onView(withId(R.id.slots_container)).check(matches(hasChildCount(3)));
            onView(withId(R.id.button_add_day)).perform(scrollTo(), click());
            onView(withId(R.id.slots_container)).check(matches(hasChildCount(4)));
            onView(withId(R.id.button_remove_day)).perform(scrollTo(), click());
            onView(withId(R.id.slots_container)).check(matches(hasChildCount(3)));
            pickSlotTemplate(0, "Pull B");
            onView(withId(R.id.button_save_routine)).perform(scrollTo(), click());

            // Edit "ABC Semanal" and turn its reminder off.
            onView(allOf(withId(R.id.button_edit), isDescendantOfA(routineCard("ABC Semanal"))))
                    .perform(click());
            onView(withId(R.id.switch_reminder)).perform(scrollTo(), click());
            onView(withId(R.id.button_save_routine)).perform(scrollTo(), click());
            onView(allOf(withId(R.id.routine_reminder),
                    isDescendantOfA(routineCard("ABC Semanal"))))
                    .check(matches(withText(R.string.routine_reminder_summary_off)));

            // Deleting requires confirmation: cancelling keeps the routine intact.
            onView(allOf(withId(R.id.button_delete), isDescendantOfA(routineCard("ABC Semanal"))))
                    .perform(click());
            onView(withText(R.string.routine_delete_title))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.action_cancel)).inRoot(isDialog()).perform(click());
            onView(withText("ABC Semanal")).check(matches(isDisplayed()));

            // Confirming delete removes it, leaving "Ciclo 3D" active on Home.
            onView(allOf(withId(R.id.button_delete), isDescendantOfA(routineCard("ABC Semanal"))))
                    .perform(click());
            onView(withText(R.string.action_delete)).inRoot(isDialog()).perform(click());
            onView(withText("ABC Semanal")).check(doesNotExist());

            pressBack();
            onView(withId(R.id.next_workout_routine_meta))
                    .check(matches(withText("Ciclo 3D · Ciclo de 3 dias")));
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Pull B (pendente)")));
        }
    }

    @Test
    public void homeCardScheduleActionsRequireBeforeAfterPreviewBeforeMutating() {
        String[] ids = saveTwoTemplates();
        String pushId = ids[0];
        String pullId = ids[1];
        LocalDate monday = LocalDate.of(2026, 9, 21);

        container().routines.saveRoutine(
                null,
                "Push/Pull",
                RoutineKind.CYCLE,
                monday,
                Arrays.asList(
                        RoutineSlot.workout(0, pushId, "Push A"),
                        RoutineSlot.workout(1, pullId, "Pull B"),
                        RoutineSlot.rest(2, null)),
                REMINDER_OFF,
                true,
                id -> { },
                RoutineAndGoalFlowTest::rethrow);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // While today already has Push A pending, Advance must stay hidden.
            onView(withId(R.id.button_start_planned)).check(matches(withText("Iniciar Push A")));
            onView(withId(R.id.button_advance))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));
            onView(withId(R.id.button_reschedule))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.button_skip))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));

            // Reschedule +1 day must show before/after preview first; Cancel leaves plan untouched.
            onView(withId(R.id.button_reschedule)).perform(click());
            onView(withText("+1 dia")).inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_routine_preview_title))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(allOf(containsString("→"), containsString("Descanso (remarcado)"))))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.action_cancel)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Push A (pendente)")));

            // Confirming Reschedule shifts today into rescheduled rest, unlocking Advance.
            onView(withId(R.id.button_reschedule)).perform(click());
            onView(withText("+1 dia")).inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_routine_preview_confirm))
                    .inRoot(isDialog()).perform(click());
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: descanso (remarcado)")));
            onView(withId(R.id.next_workout_upcoming))
                    .check(matches(withText("Em 1 dia · Push A")));
            onView(withId(R.id.button_advance))
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));

            // Advance requires preview; confirming launches Push A linked to today.
            onView(withId(R.id.button_advance)).perform(click());
            onView(withText(R.string.home_routine_preview_title))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.home_routine_preview_confirm_start))
                    .inRoot(isDialog()).perform(click());

            finishOpenedWorkout();
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Push A (concluído)")));

            // Next day (Tue 22): Pull B is planned; Skip must show preview before applying.
            advanceDays(1);
            scenario.recreate();
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Pull B (pendente)")));

            onView(withId(R.id.button_skip)).perform(click());
            onView(withText(R.string.home_routine_preview_title))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(containsString("quebra a sequência de aderência")))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.action_cancel)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Pull B (pendente)")));

            onView(withId(R.id.button_skip)).perform(click());
            onView(withText(R.string.home_routine_preview_confirm))
                    .inRoot(isDialog()).perform(click());
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Pull B (pulado)")));

            // Following cycle (Thu 24): clicking "Iniciar Push A" links the session to the plan.
            advanceDays(2);
            scenario.recreate();
            onView(withId(R.id.button_start_planned)).perform(click());
            finishOpenedWorkout();
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Push A (concluído)")));
            List<RoutineSessionRow> completed =
                    container().database.routineDao().findCompletedRoutineSessions();
            boolean linkedToPlan = false;
            for (RoutineSessionRow row : completed) {
                if ("2026-09-24".equals(row.routineDate) && row.routineId != null) {
                    linkedToPlan = true;
                    break;
                }
            }
            assertTrue("button_start_planned must link finished session to (routineId, today)",
                    linkedToPlan);
        }
    }

    @Test
    public void differentWorkoutSupportsBothSubstituteWithPreviewAndExtraWithoutChangingPlan() {
        String[] ids = saveTwoTemplates();
        String pushId = ids[0];
        String pullId = ids[1];
        LocalDate monday = LocalDate.of(2026, 9, 21);

        container().routines.saveRoutine(
                null,
                "Semana Fixa",
                RoutineKind.WEEKLY,
                monday,
                Arrays.asList(
                        RoutineSlot.workout(0, pushId, "Push A"),
                        RoutineSlot.rest(1, null),
                        RoutineSlot.workout(2, pullId, "Pull B"),
                        RoutineSlot.rest(3, null),
                        RoutineSlot.rest(4, null),
                        RoutineSlot.rest(5, null),
                        RoutineSlot.rest(6, null)),
                REMINDER_OFF,
                true,
                id -> { },
                RoutineAndGoalFlowTest::rethrow);

        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            // Option 1: Extra workout keeps today's Push A pending (0 decided days -> undecided adherence).
            onView(withId(R.id.button_different_workout)).perform(click());
            onView(withText("Pull B")).inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_routine_different_extra))
                    .inRoot(isDialog()).perform(click());
            finishOpenedWorkout();

            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Push A (pendente)")));
            onView(withId(R.id.consistency_body)).perform(scrollTo())
                    .check(matches(withText(containsString("1 treino"))));
            onView(withId(R.id.adherence_body)).perform(scrollTo())
                    .check(matches(withText(R.string.home_adherence_undecided)));

            // Option 2: Substitute requires schedule preview first; Cancel leaves Push A pending.
            onView(withId(R.id.button_different_workout)).perform(scrollTo(), click());
            onView(withText("Pull B")).inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_routine_different_substitute))
                    .inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_routine_preview_title))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(containsString("Pull B (substituído)")))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText(R.string.action_cancel)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Push A (pendente)")));

            // Confirming Substitute logs Pull B against today's slot and counts the earlier extra.
            onView(withId(R.id.button_different_workout)).perform(scrollTo(), click());
            onView(withText("Pull B")).inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_routine_different_substitute))
                    .inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_routine_preview_confirm_start))
                    .inRoot(isDialog()).perform(click());
            finishOpenedWorkout();

            onView(withId(R.id.next_workout_today))
                    .check(matches(withText("Hoje: Pull B (concluído)")));
            onView(withId(R.id.adherence_detail)).perform(scrollTo())
                    .check(matches(withText(containsString("1 treino extra"))));
        }
    }

    @Test
    public void metricsSeparateConsistencyFromAdherenceAndNeverInventZeroPercent() {
        String[] ids = saveTwoTemplates();
        String pushId = ids[0];
        performAdHocWorkout(pushId);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // Without an active routine: Consistency works from workout history, Adherence is hidden.
            onView(withId(R.id.consistency_body)).perform(scrollTo())
                    .check(matches(withText(
                            "Sequência atual: 1 dia · Melhor: 1 dia · Nesta semana: 1 treino")));
            onView(withId(R.id.adherence_section))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            // Activate a routine whose anchor starts tomorrow (0 decided days): never invent 0%.
            LocalDate tomorrow = LocalDate.of(2026, 9, 22);
            container().routines.saveRoutine(
                    null,
                    "Começa amanhã",
                    RoutineKind.CYCLE,
                    tomorrow,
                    Arrays.asList(
                            RoutineSlot.workout(0, pushId, "Push A"),
                            RoutineSlot.rest(1, null)),
                    REMINDER_OFF,
                    true,
                    id -> { },
                    RoutineAndGoalFlowTest::rethrow);
            scenario.recreate();

            onView(withId(R.id.adherence_section)).perform(scrollTo())
                    .check(matches(withEffectiveVisibility(Visibility.VISIBLE)));
            onView(withId(R.id.adherence_body)).perform(scrollTo())
                    .check(matches(withText(R.string.home_adherence_undecided)));
            onView(withId(R.id.adherence_detail))
                    .check(matches(withEffectiveVisibility(Visibility.GONE)));

            // Weekly Goal (ROU-05): starts empty, validates 1..14, tracks current week progress.
            onView(withId(R.id.goal_body)).perform(scrollTo())
                    .check(matches(withText(R.string.home_goal_empty)));
            onView(withId(R.id.button_edit_goal)).perform(scrollTo(), click());
            onView(withId(R.id.goal_target_input)).inRoot(isDialog()).perform(replaceText("20"));
            onView(withText(R.string.action_save)).inRoot(isDialog()).perform(click());
            onView(withText(R.string.home_goal_error_range))
                    .inRoot(isDialog()).check(matches(isDisplayed()));

            onView(withId(R.id.goal_target_input)).inRoot(isDialog()).perform(replaceText("1"));
            onView(withText(R.string.action_save)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.goal_body)).perform(scrollTo())
                    .check(matches(withText(
                            "1 de 1 treinos nesta semana · Meta atingida nesta semana")));
            onView(withId(R.id.goal_streak)).perform(scrollTo())
                    .check(matches(withText(
                            "Sequência de metas cumpridas: 1 semana (melhor: 1 semana)")));

            onView(withId(R.id.button_clear_goal)).perform(scrollTo(), click());
            onView(withText(R.string.home_goal_clear)).inRoot(isDialog()).perform(click());
            onView(withId(R.id.goal_body)).perform(scrollTo())
                    .check(matches(withText(R.string.home_goal_empty)));
        }
    }

    @Test
    public void anchorDatePickerUsesUtcPickedDaysInSaoPauloTimezone() {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.button_manage_routines)).perform(click());
            onView(withId(R.id.fab_new_routine)).perform(click());

            onView(withId(R.id.button_anchor_date)).perform(scrollTo(), click());
            onView(withId(com.google.android.material.R.id.confirm_button))
                    .inRoot(isDialog()).perform(click());

            // Clock is 2026-09-21; UTC-3 must NOT shift MaterialDatePicker UTC millis back to 20 set.
            onView(withId(R.id.button_anchor_date))
                    .check(matches(withText("Data âncora: 21 de set. de 2026")));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    private static void pickSlotTemplate(int slotIndex, String templateName) {
        onView(allOf(
                withId(R.id.slot_template_button),
                isDescendantOfA(allOf(
                        withParent(withId(R.id.slots_container)),
                        withParentIndex(slotIndex)))))
                .perform(scrollTo(), click());
        onView(withText(templateName)).inRoot(isDialog()).perform(click());
    }

    private static Matcher<View> routineCard(String routineName) {
        return allOf(withParent(withId(R.id.list)), hasDescendant(withText(routineName)));
    }

    private static void finishOpenedWorkout() {
        onView(setRow(0, R.id.weight_input)).perform(replaceText("20"));
        onView(setRow(0, R.id.reps_input)).perform(replaceText("10"));
        onView(setRow(0, R.id.button_done)).perform(click());
        onView(withId(R.id.button_finish)).perform(click());
        onView(withText(R.string.summary_close)).inRoot(isDialog()).perform(click());
    }

    private static Matcher<View> setRow(int index, int viewId) {
        return allOf(withId(viewId), isDescendantOfA(
                allOf(withParent(withId(R.id.list)), withParentIndex(index + 1))));
    }

    private static String[] saveTwoTemplates() {
        AppContainer app = container();
        List<ExerciseSummary> library;
        try {
            library = LiveDataTestUtil.getOrAwaitValue(
                    app.exercises.observeLibrary(ExerciseFilter.none()));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        String pushId = saveSingleExerciseTemplate(app, "Push A", library.get(0).id());
        String pullId = saveSingleExerciseTemplate(app, "Pull B", library.get(1).id());
        return new String[]{pushId, pullId};
    }

    private static String saveSingleExerciseTemplate(AppContainer app, String name, String exerciseId) {
        AtomicReference<List<ExerciseRef>> refs = new AtomicReference<>();
        app.exercises.loadRefs(Collections.singletonList(exerciseId), refs::set,
                RoutineAndGoalFlowTest::rethrow);
        TemplateDraft draft = TemplateDraft.newTemplate(app.ids);
        draft.rename(name);
        draft.addExercises(refs.get(), new TemplateDefaults(1, RepRange.exactly(10), 20, 90));
        AtomicReference<String> id = new AtomicReference<>();
        app.templates.save(draft, id::set, RoutineAndGoalFlowTest::rethrow);
        return id.get();
    }

    private static void performAdHocWorkout(String templateId) {
        AppContainer app = container();
        AtomicReference<String> sessionId = new AtomicReference<>();
        app.activeSessions.startFromTemplate(templateId, sessionId::set,
                RoutineAndGoalFlowTest::rethrow);
        AtomicReference<ActiveSession> session = new AtomicReference<>();
        app.activeSessions.loadSession(sessionId.get(), session::set,
                RoutineAndGoalFlowTest::rethrow);
        for (LoggedSet set : session.get().exercises().get(0).sets()) {
            app.activeSessions.confirmSet(sessionId.get(), set.id(),
                    new SetValues(Weight.of(20.0, WeightUnit.KILOGRAM), 10, null, null, null),
                    () -> { }, RoutineAndGoalFlowTest::rethrow);
        }
        app.activeSessions.finish(sessionId.get(), summary -> { },
                RoutineAndGoalFlowTest::rethrow);
    }

    private static void advanceDays(long days) {
        ((TestGymApplication) ApplicationProvider.getApplicationContext()).clock()
                .advance(Duration.ofDays(days));
    }

    private static AppContainer container() {
        return ((GymApplication) ApplicationProvider.getApplicationContext()).container();
    }

    private static void rethrow(Throwable error) {
        throw new AssertionError(error);
    }
}
