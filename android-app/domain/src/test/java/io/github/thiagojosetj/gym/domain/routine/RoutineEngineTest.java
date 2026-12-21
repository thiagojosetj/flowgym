package io.github.thiagojosetj.gym.domain.routine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RoutineEngineTest {

    private static final LocalDate MONDAY_ANCHOR = LocalDate.of(2026, 9, 21);

    private static Routine weeklyPushPullLegs() {
        return new Routine(
                "r-weekly",
                "Push / Pull / Legs",
                RoutineKind.WEEKLY,
                MONDAY_ANCHOR,
                Arrays.asList(
                        RoutineSlot.workout(0, "tpl-push", "Push"),
                        RoutineSlot.workout(1, "tpl-pull", "Pull"),
                        RoutineSlot.rest(2, "Descanso"),
                        RoutineSlot.workout(3, "tpl-legs", "Legs"),
                        RoutineSlot.workout(4, "tpl-upper", "Upper"),
                        RoutineSlot.rest(5, "Descanso"),
                        RoutineSlot.rest(6, "Descanso")));
    }

    private static Routine threeDayCycle() {
        return new Routine(
                "r-cycle",
                "Ciclo ABC",
                RoutineKind.CYCLE,
                MONDAY_ANCHOR,
                Arrays.asList(
                        RoutineSlot.workout(0, "tpl-a", "Treino A"),
                        RoutineSlot.workout(1, "tpl-b", "Treino B"),
                        RoutineSlot.rest(2, "Descanso")));
    }

    @Test
    public void routineValidationRejectsInvalidShapesAndWeeklySlotCount() {
        List<RoutineSlot> allRest = Arrays.asList(
                RoutineSlot.rest(0, "D1"), RoutineSlot.rest(1, "D2"));
        assertThrows(IllegalArgumentException.class, () -> new Routine(
                "r1", "Só descanso", RoutineKind.CYCLE, MONDAY_ANCHOR, allRest));

        List<RoutineSlot> sixWeekly = Arrays.asList(
                RoutineSlot.workout(0, "t1", "A"),
                RoutineSlot.rest(1, "D"),
                RoutineSlot.workout(2, "t2", "B"),
                RoutineSlot.rest(3, "D"),
                RoutineSlot.workout(4, "t3", "C"),
                RoutineSlot.rest(5, "D"));
        assertThrows(IllegalArgumentException.class, () -> new Routine(
                "r2", "Sem domingo", RoutineKind.WEEKLY, MONDAY_ANCHOR, sixWeekly));

        List<RoutineSlot> gapIndex = Arrays.asList(
                RoutineSlot.workout(0, "t1", "A"),
                RoutineSlot.workout(2, "t2", "B"));
        assertThrows(IllegalArgumentException.class, () -> new Routine(
                "r3", "Gap", RoutineKind.CYCLE, MONDAY_ANCHOR, gapIndex));

        assertThrows(IllegalArgumentException.class, () -> new Routine(
                "r4", "   ", RoutineKind.CYCLE, MONDAY_ANCHOR,
                Collections.singletonList(RoutineSlot.workout(0, "t1", "A"))));

        assertThrows(IllegalArgumentException.class, () ->
                RoutineAdjustment.shift("adj1", MONDAY_ANCHOR, 0, 1L));
        assertThrows(IllegalArgumentException.class, () ->
                RoutineAdjustment.shift("adj2", MONDAY_ANCHOR, 31, 1L));
    }

    @Test
    public void weeklyRoutineResolvesDaysByDayOfWeekAndReturnsBeforeRoutineEarlier() {
        Routine weekly = weeklyPushPullLegs();
        LocalDate before = MONDAY_ANCHOR.minusDays(1);
        LocalDate wednesday = MONDAY_ANCHOR.plusDays(2);
        LocalDate thursday = MONDAY_ANCHOR.plusDays(3);

        PlannedDay sunBefore = RoutineEngine.dayAt(
                weekly, Collections.emptyList(), Collections.emptyList(), before, thursday);
        assertEquals(PlannedDay.DayKind.BEFORE_ROUTINE, sunBefore.kind());
        assertEquals(PlannedDay.DayStatus.BEFORE_ROUTINE, sunBefore.status());

        PlannedDay mon = RoutineEngine.dayAt(
                weekly, Collections.emptyList(), Collections.emptyList(), MONDAY_ANCHOR, thursday);
        assertEquals("tpl-push", mon.templateId());
        assertEquals(PlannedDay.DayStatus.MISSED, mon.status());

        PlannedDay wed = RoutineEngine.dayAt(
                weekly, Collections.emptyList(), Collections.emptyList(), wednesday, thursday);
        assertEquals(PlannedDay.DayKind.REST, wed.kind());
        assertEquals(PlannedDay.DayStatus.REST_HONORED, wed.status());

        PlannedDay thu = RoutineEngine.dayAt(
                weekly, Collections.emptyList(), Collections.emptyList(), thursday, thursday);
        assertEquals("tpl-legs", thu.templateId());
        assertEquals(PlannedDay.DayStatus.PENDING, thu.status());
    }

    @Test
    public void weeklyRoutineRefusesToSlideEvenIfShiftIsPassedOrPreviewed() {
        Routine weekly = weeklyPushPullLegs();
        RoutineAdjustment shift = RoutineAdjustment.shift("sh1", MONDAY_ANCHOR, 1, 10L);

        assertThrows(IllegalArgumentException.class, () -> RoutineEngine.previewAdjustment(
                weekly,
                Collections.emptyList(),
                shift,
                Collections.emptyList(),
                MONDAY_ANCHOR,
                MONDAY_ANCHOR,
                MONDAY_ANCHOR.plusDays(6)));

        PlannedDay tuesday = RoutineEngine.dayAt(
                weekly,
                Collections.singletonList(shift),
                Collections.emptyList(),
                MONDAY_ANCHOR.plusDays(1),
                MONDAY_ANCHOR);
        assertEquals("tpl-pull", tuesday.templateId());
    }

    @Test
    public void cyclePositiveShiftReschedulesForwardWithoutRewritingDaysBeforeEffectiveDate() {
        Routine cycle = threeDayCycle();
        LocalDate tuesday = MONDAY_ANCHOR.plusDays(1);
        LocalDate wednesday = MONDAY_ANCHOR.plusDays(2);
        LocalDate thursday = MONDAY_ANCHOR.plusDays(3);
        LocalDate friday = MONDAY_ANCHOR.plusDays(4);

        List<RoutineSession> sessions = Collections.singletonList(
                RoutineSession.forRoutine("s1", MONDAY_ANCHOR, "tpl-a", cycle.id(), MONDAY_ANCHOR));
        // On Tuesday (originally B), delay schedule by +2 days -> Tue and Wed become RESCHEDULED_REST,
        // B lands on Thursday, rest lands on Friday.
        RoutineAdjustment delayTwo = RoutineAdjustment.shift("adj-1", tuesday, 2, 100L);

        SchedulePreview preview = RoutineEngine.previewAdjustment(
                cycle,
                Collections.emptyList(),
                delayTwo,
                sessions,
                tuesday,
                MONDAY_ANCHOR,
                friday);
        assertTrue(preview.hasChanges());
        assertEquals("tpl-b", preview.before().get(1).templateId());

        List<PlannedDay> after = preview.after();
        // Monday stays untouched (past not rewritten).
        assertEquals("tpl-a", after.get(0).templateId());
        assertEquals(PlannedDay.DayStatus.COMPLETED, after.get(0).status());

        // Tuesday (today) and Wednesday (future) become rescheduled rest.
        assertEquals(PlannedDay.DayKind.RESCHEDULED_REST, after.get(1).kind());
        assertEquals(PlannedDay.DayStatus.RESCHEDULED, after.get(1).status());
        assertEquals(PlannedDay.DayKind.RESCHEDULED_REST, after.get(2).kind());
        assertEquals(PlannedDay.DayStatus.UPCOMING, after.get(2).status());

        // B moves to Thursday; Rest moves to Friday.
        assertEquals("tpl-b", after.get(3).templateId());
        assertEquals(PlannedDay.DayStatus.UPCOMING, after.get(3).status());
        assertEquals(PlannedDay.DayKind.REST, after.get(4).kind());

        // Querying directly with evalStart AFTER the shift keeps the exact same offset.
        PlannedDay directThu = RoutineEngine.dayAt(
                cycle, Collections.singletonList(delayTwo), sessions, thursday, thursday);
        assertEquals("tpl-b", directThu.templateId());
        assertEquals(PlannedDay.DayStatus.PENDING, directThu.status());
    }

    @Test
    public void cycleNegativeShiftCancelsDeferredDaysFirstThenAdvancesCycle() {
        Routine cycle = threeDayCycle();
        LocalDate tuesday = MONDAY_ANCHOR.plusDays(1);
        LocalDate wednesday = MONDAY_ANCHOR.plusDays(2);
        LocalDate thursday = MONDAY_ANCHOR.plusDays(3);

        // Defer +2 on Tuesday (deferred Tue & Wed, B -> Thu). Then on Wednesday advance -1
        // so 1 deferred day is cancelled and B moves up to Thursday -> Wednesday (now deferredRemaining = 0 on Thu?):
        // Wait: on Tue deferred=2 (Tue rest), Wed step consumes 1 -> remaining=1 (Wed rest), then -1 cancels that 1 -> B lands on Wed!
        List<RoutineAdjustment> cancelOneDefer = Arrays.asList(
                RoutineAdjustment.shift("s-pos", tuesday, 2, 10L),
                RoutineAdjustment.shift("s-neg", wednesday, -1, 20L));

        PlannedDay wedPlan = RoutineEngine.dayAt(
                cycle, cancelOneDefer, Collections.emptyList(), wednesday, wednesday);
        assertEquals("tpl-b", wedPlan.templateId());
        assertEquals(PlannedDay.DayStatus.PENDING, wedPlan.status());

        // Without prior deferral, advancing -1 on a scheduled Rest day pulls A from Thursday to Wednesday.
        RoutineAdjustment pullForward = RoutineAdjustment.shift("pull", wednesday, -1, 30L);
        PlannedDay pulledWed = RoutineEngine.dayAt(
                cycle, Collections.singletonList(pullForward), Collections.emptyList(), wednesday, wednesday);
        assertEquals("tpl-a", pulledWed.templateId());

        PlannedDay shiftedThu = RoutineEngine.dayAt(
                cycle, Collections.singletonList(pullForward), Collections.emptyList(), thursday, wednesday);
        assertEquals("tpl-b", shiftedThu.templateId());
    }

    @Test
    public void skipLeavesScheduleUnshiftedAndRefusesRestDay() {
        Routine cycle = threeDayCycle();
        LocalDate tuesday = MONDAY_ANCHOR.plusDays(1);
        LocalDate wednesday = MONDAY_ANCHOR.plusDays(2);
        LocalDate thursday = MONDAY_ANCHOR.plusDays(3);

        RoutineAdjustment skipTuesday = RoutineAdjustment.skip("skip-1", tuesday, 10L);
        List<PlannedDay> days = RoutineEngine.schedule(
                cycle, Collections.singletonList(skipTuesday), Collections.emptyList(),
                thursday, MONDAY_ANCHOR, thursday);

        assertEquals(PlannedDay.DayStatus.SKIPPED, days.get(1).status());
        assertEquals(PlannedDay.DayKind.REST, days.get(2).kind());
        assertEquals("tpl-a", days.get(3).templateId());

        // Skipping a rest day (Wednesday) is rejected.
        RoutineAdjustment skipRest = RoutineAdjustment.skip("skip-rest", wednesday, 20L);
        assertThrows(IllegalArgumentException.class, () -> RoutineEngine.previewAdjustment(
                cycle,
                Collections.singletonList(skipTuesday),
                skipRest,
                Collections.emptyList(),
                wednesday,
                MONDAY_ANCHOR,
                thursday));
    }

    @Test
    public void substituteVsExtraWorkoutFollowsProductSpecRules() {
        Routine cycle = threeDayCycle();
        LocalDate tuesday = MONDAY_ANCHOR.plusDays(1);
        LocalDate wednesday = MONDAY_ANCHOR.plusDays(2);

        // Standalone workout with a DIFFERENT template does NOT fulfill Tuesday's planned workout;
        // it counts as an extra session instead (PRODUCT_SPEC §12.2).
        RoutineSession extraOnTue = RoutineSession.standalone("sess-extra", tuesday, "tpl-custom");
        PlannedDay tueWithExtra = RoutineEngine.dayAt(
                cycle, Collections.emptyList(), Collections.singletonList(extraOnTue), tuesday, tuesday);
        assertEquals(PlannedDay.DayStatus.PENDING, tueWithExtra.status());
        assertFalse(tueWithExtra.substituted());
        assertEquals(1, tueWithExtra.extraSessionCount());

        // Choosing SUBSTITUTE fulfills the slot with the substituted template without shifting Wednesday.
        RoutineAdjustment subTue = RoutineAdjustment.substitute(
                "sub-1", tuesday, "tpl-custom", "sess-extra", 10L);
        PlannedDay tueSubstituted = RoutineEngine.dayAt(
                cycle, Collections.singletonList(subTue), Collections.singletonList(extraOnTue), tuesday, tuesday);
        assertEquals("tpl-custom", tueSubstituted.templateId());
        assertTrue(tueSubstituted.substituted());
        assertEquals(PlannedDay.DayStatus.COMPLETED, tueSubstituted.status());
        assertEquals(0, tueSubstituted.extraSessionCount());

        // Training on a planned rest day (Q3) honors the rest day AND records an extra session.
        RoutineSession restDayExtra = RoutineSession.standalone("sess-rest-extra", wednesday, "tpl-a");
        PlannedDay wedExtra = RoutineEngine.dayAt(
                cycle, Collections.emptyList(), Collections.singletonList(restDayExtra), wednesday, wednesday);
        assertEquals(PlannedDay.DayKind.REST, wedExtra.kind());
        assertEquals(PlannedDay.DayStatus.REST_HONORED, wedExtra.status());
        assertEquals(1, wedExtra.extraSessionCount());
    }

    @Test
    public void nextWorkoutSummaryReflectsPendingTodayRestDayAndWeeklyLimits() {
        Routine cycle = threeDayCycle();
        Routine weekly = weeklyPushPullLegs();
        LocalDate tuesday = MONDAY_ANCHOR.plusDays(1);
        LocalDate wednesday = MONDAY_ANCHOR.plusDays(2);

        // On Tuesday with nothing done yet: nextWorkout is today (daysUntil == 0), canSkip true, canAdvance false.
        NextWorkoutSummary pendingToday = RoutineEngine.nextWorkout(
                cycle, Collections.emptyList(), Collections.emptyList(), tuesday);
        assertNotNull(pendingToday.nextWorkout());
        assertEquals(tuesday, pendingToday.nextWorkout().date());
        assertEquals(0, pendingToday.daysUntilNextWorkout());
        assertFalse(pendingToday.canAdvance());
        assertTrue(pendingToday.canReschedule());
        assertTrue(pendingToday.canSkip());

        // On Wednesday (Rest day): nextWorkout skips rest to Thursday (daysUntil == 1), canAdvance true.
        NextWorkoutSummary restToday = RoutineEngine.nextWorkout(
                cycle, Collections.emptyList(), Collections.emptyList(), wednesday);
        assertEquals(MONDAY_ANCHOR.plusDays(3), restToday.nextWorkout().date());
        assertEquals(1, restToday.daysUntilNextWorkout());
        assertTrue(restToday.canAdvance());
        assertTrue(restToday.canReschedule());
        assertFalse(restToday.canSkip());

        // On Weekly Wednesday (Rest day): neither advance nor reschedule is permitted.
        NextWorkoutSummary weeklyRest = RoutineEngine.nextWorkout(
                weekly, Collections.emptyList(), Collections.emptyList(), wednesday);
        assertEquals(MONDAY_ANCHOR.plusDays(3), weeklyRest.nextWorkout().date());
        assertEquals(1, weeklyRest.daysUntilNextWorkout());
        assertFalse(weeklyRest.canAdvance());
        assertFalse(weeklyRest.canReschedule());
        assertFalse(weeklyRest.canSkip());

        // Before anchorDate: summary points to anchorDate workout and disallows advance/reschedule/skip.
        NextWorkoutSummary beforeStart = RoutineEngine.nextWorkout(
                cycle, Collections.emptyList(), Collections.emptyList(), MONDAY_ANCHOR.minusDays(2));
        assertEquals(PlannedDay.DayStatus.BEFORE_ROUTINE, beforeStart.todayPlan().status());
        assertNotNull(beforeStart.nextWorkout());
        assertEquals(MONDAY_ANCHOR, beforeStart.nextWorkout().date());
        assertEquals(2, beforeStart.daysUntilNextWorkout());
        assertFalse(beforeStart.canAdvance());
        assertFalse(beforeStart.canReschedule());
        assertFalse(beforeStart.canSkip());
    }

    @Test
    public void rejectAdjustmentBeforeAnchorDateAndInvertedScheduleRange() {
        Routine cycle = threeDayCycle();
        RoutineAdjustment beforeAnchor = RoutineAdjustment.skip(
                "bad", MONDAY_ANCHOR.minusDays(1), 1L);
        assertThrows(IllegalArgumentException.class, () -> RoutineEngine.previewAdjustment(
                cycle, Collections.emptyList(), beforeAnchor, Collections.emptyList(),
                MONDAY_ANCHOR, MONDAY_ANCHOR, MONDAY_ANCHOR.plusDays(3)));

        assertThrows(IllegalArgumentException.class, () -> RoutineEngine.schedule(
                cycle, Collections.emptyList(), Collections.emptyList(),
                MONDAY_ANCHOR, MONDAY_ANCHOR.plusDays(2), MONDAY_ANCHOR));

        assertNull(cycle.baseSlotFor(MONDAY_ANCHOR.minusDays(1)));
    }

    @Test
    public void completedOrSkippedTodayCanShiftOnlyFromTomorrowAndRetainsItsOutcome() {
        Routine cycle = threeDayCycle();
        LocalDate today = MONDAY_ANCHOR;
        LocalDate tomorrow = today.plusDays(1);
        List<RoutineSession> completed = Collections.singletonList(
                RoutineSession.forRoutine("done", today, "tpl-a", cycle.id(), today));
        List<RoutineAdjustment> skipped = Collections.singletonList(
                RoutineAdjustment.skip("skip", today, 1));

        NextWorkoutSummary doneSummary = RoutineEngine.nextWorkout(
                cycle, Collections.emptyList(), completed, today);
        NextWorkoutSummary skippedSummary = RoutineEngine.nextWorkout(
                cycle, skipped, Collections.emptyList(), today);
        assertEquals(tomorrow, doneSummary.shiftDate());
        assertEquals(tomorrow, skippedSummary.shiftDate());
        assertTrue(doneSummary.canReschedule());
        assertFalse(doneSummary.canAdvance()); // tomorrow may no longer be advanced into today
        assertFalse(skippedSummary.canAdvance());

        for (RoutineAdjustment candidate : Arrays.asList(
                RoutineAdjustment.shift("delay-today", today, 1, 10),
                RoutineAdjustment.shift("advance-today", today, -1, 10),
                RoutineAdjustment.skip("skip-today", today, 10),
                RoutineAdjustment.substitute("sub-today", today, "tpl-b", null, 10))) {
            assertThrows(IllegalArgumentException.class, () -> RoutineEngine.previewAdjustment(
                    cycle, Collections.emptyList(), candidate, completed, today, today, tomorrow));
            assertThrows(IllegalArgumentException.class, () -> RoutineEngine.previewAdjustment(
                    cycle, skipped, candidate, Collections.emptyList(), today, today, tomorrow));
        }

        RoutineAdjustment delayTomorrow = RoutineAdjustment.shift("delay-tomorrow", tomorrow, 1, 10);
        SchedulePreview donePreview = RoutineEngine.previewAdjustment(cycle, Collections.emptyList(),
                delayTomorrow, completed, today, today, tomorrow.plusDays(1));
        assertEquals(PlannedDay.DayStatus.COMPLETED, donePreview.after().get(0).status());
        assertEquals(0, donePreview.after().get(0).extraSessionCount());
        assertEquals("tpl-b", donePreview.after().get(2).templateId());
        SchedulePreview skippedPreview = RoutineEngine.previewAdjustment(cycle, skipped,
                delayTomorrow, Collections.emptyList(), today, today, tomorrow.plusDays(1));
        assertEquals(PlannedDay.DayStatus.SKIPPED, skippedPreview.after().get(0).status());

        RoutineReminderPolicy.NextReminder reminder = RoutineReminderPolicy.nextReminder(cycle,
                Collections.singletonList(delayTomorrow), completed,
                new RoutineReminderConfig(true, java.time.LocalTime.of(18, 0), 0),
                today.atTime(20, 0));
        assertNotNull(reminder);
        assertEquals(tomorrow.plusDays(1), reminder.workoutDate());
        assertEquals("tpl-b", reminder.templateId());
    }

    @Test
    public void aShiftCannotSilentlyEraseAnAlreadySkippedFutureWorkout() {
        Routine cycle = threeDayCycle();
        LocalDate today = MONDAY_ANCHOR;
        RoutineAdjustment skipTomorrow = RoutineAdjustment.skip("future-skip", today.plusDays(1), 1);
        RoutineAdjustment delay = RoutineAdjustment.shift("delay-today", today, 2, 10);
        assertThrows(IllegalArgumentException.class, () -> RoutineEngine.previewAdjustment(
                cycle, Collections.singletonList(skipTomorrow), delay, Collections.emptyList(),
                today, today, today.plusDays(3)));
    }
}
