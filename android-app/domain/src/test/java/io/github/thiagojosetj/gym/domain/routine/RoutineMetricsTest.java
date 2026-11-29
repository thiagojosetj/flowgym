package io.github.thiagojosetj.gym.domain.routine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class RoutineMetricsTest {

    private static final LocalDate MONDAY_ANCHOR = LocalDate.of(2026, 9, 21);

    private static Routine threeDayCycle() {
        return new Routine(
                "r-cycle",
                "Ciclo ABC",
                RoutineKind.CYCLE,
                MONDAY_ANCHOR,
                Arrays.asList(
                        RoutineSlot.workout(0, "tpl-a", "A"),
                        RoutineSlot.workout(1, "tpl-b", "B"),
                        RoutineSlot.rest(2, "Descanso")));
    }

    @Test
    public void consistencyMetricsHandlesMultipleSessionsPerDayOngoingTodayAndWeekStarts() {
        // Sunday Sep 20 .. Tuesday Sep 22: Sep 20 & Sep 21 trained (2 sessions on Sep 21), today Sep 22 still empty.
        LocalDate sun = LocalDate.of(2026, 9, 20);
        LocalDate mon = LocalDate.of(2026, 9, 21);
        LocalDate tue = LocalDate.of(2026, 9, 22);
        List<LocalDate> dates = Arrays.asList(
                LocalDate.of(2026, 9, 14),
                LocalDate.of(2026, 9, 15),
                LocalDate.of(2026, 9, 16),
                sun,
                mon,
                mon,
                tue.plusDays(1)); // Future date must be ignored.

        ConsistencyMetrics sundayWeek = ConsistencyMetrics.of(dates, tue, DayOfWeek.SUNDAY);
        assertEquals(2, sundayWeek.currentDayStreak()); // Sun + Mon alive because today hasn't ended.
        assertEquals(3, sundayWeek.longestDayStreak()); // Sep 14, 15, 16.
        assertEquals(3, sundayWeek.sessionsInCurrentWeek()); // Sun + 2 on Mon.
        assertEquals(5, sundayWeek.totalTrainedDays());
        assertEquals(6, sundayWeek.totalSessions());

        ConsistencyMetrics mondayWeek = ConsistencyMetrics.of(dates, tue, DayOfWeek.MONDAY);
        assertEquals(2, mondayWeek.sessionsInCurrentWeek()); // Only Mon's 2 sessions belong to Mon..Sun week.

        // Skipping yesterday breaks currentDayStreak immediately.
        ConsistencyMetrics broken = ConsistencyMetrics.of(
                Collections.singletonList(sun), tue, DayOfWeek.SUNDAY);
        assertEquals(0, broken.currentDayStreak());
        assertEquals(1, broken.longestDayStreak());
    }

    @Test
    public void adherenceReturnsNullPercentagesWhenNoDecidedDaysExist() {
        Routine cycle = threeDayCycle();

        AdherenceMetrics beforeAnchor = AdherenceMetrics.of(
                cycle, Collections.emptyList(), Collections.emptyList(), MONDAY_ANCHOR.minusDays(1));
        assertNull(beforeAnchor.adherencePercent());
        assertNull(beforeAnchor.workoutAdherencePercent());
        assertEquals(0, beforeAnchor.currentStreakDays());

        // On anchor day while today's workout is still PENDING, decided days = 0 -> null (never 0% or 100%).
        AdherenceMetrics pendingFirstDay = AdherenceMetrics.of(
                cycle, Collections.emptyList(), Collections.emptyList(), MONDAY_ANCHOR);
        assertNull(pendingFirstDay.adherencePercent());
        assertNull(pendingFirstDay.workoutAdherencePercent());
        assertEquals(0, pendingFirstDay.currentStreakDays());
    }

    @Test
    public void adherenceHonorsRestAndReschedulesBreaksOnSkipAndSeparatesFromConsistency() {
        Routine cycle = threeDayCycle();
        LocalDate mon = MONDAY_ANCHOR;
        LocalDate tue = MONDAY_ANCHOR.plusDays(1);
        LocalDate wed = MONDAY_ANCHOR.plusDays(2);
        LocalDate thu = MONDAY_ANCHOR.plusDays(3);

        // Mon (A) done, Tue rescheduled (+1 -> Tue RESCHEDULED_REST, Wed becomes B and is done, Thu becomes Rest and has extra session).
        RoutineAdjustment delayTue = RoutineAdjustment.shift("sh-1", tue, 1, 10L);
        List<RoutineSession> sessions = Arrays.asList(
                RoutineSession.forRoutine("s1", mon, "tpl-a", cycle.id(), mon),
                RoutineSession.forRoutine("s2", wed, "tpl-b", cycle.id(), wed),
                RoutineSession.standalone("s3", thu, "tpl-extra"));

        AdherenceMetrics adherence = AdherenceMetrics.of(
                cycle, Collections.singletonList(delayTue), sessions, thu);

        // Mon (COMPLETED) + Tue (RESCHEDULED) + Wed (COMPLETED) + Thu (REST_HONORED with extra) => 4-day adherence streak!
        assertEquals(4, adherence.currentStreakDays());
        assertEquals(4, adherence.longestStreakDays());
        assertEquals(2, adherence.completedWorkouts());
        assertEquals(0, adherence.missedWorkouts());
        assertEquals(0, adherence.skippedWorkouts());
        assertEquals(1, adherence.honoredRestDays());
        assertEquals(1, adherence.rescheduledDays());
        assertEquals(1, adherence.extraSessions()); // Extra workout on rest day counted without breaking adherence (Q3).
        assertEquals(1, adherence.shiftAdjustmentCount());
        assertEquals(Integer.valueOf(100), adherence.adherencePercent());
        assertEquals(Integer.valueOf(100), adherence.workoutAdherencePercent());

        // Consistency only sees raw trained days (Mon, Thu without Tue -> streak ends Thu=1, longest=2 for Wed+Thu).
        ConsistencyMetrics consistency = ConsistencyMetrics.of(
                Arrays.asList(mon, wed, thu), thu, DayOfWeek.MONDAY);
        assertEquals(2, consistency.currentDayStreak());
        assertEquals(2, consistency.longestDayStreak());
    }

    @Test
    public void skipBreaksAdherenceStreakAndMissedLowersPercentage() {
        Routine cycle = threeDayCycle();
        LocalDate mon = MONDAY_ANCHOR;
        LocalDate tue = MONDAY_ANCHOR.plusDays(1);
        LocalDate wed = MONDAY_ANCHOR.plusDays(2);
        LocalDate thu = MONDAY_ANCHOR.plusDays(3);

        // Mon done, Tue SKIPPED (Q2 breaks adherence), Wed Rest honored, Thu PENDING.
        List<RoutineAdjustment> adjustments = Collections.singletonList(
                RoutineAdjustment.skip("skip-tue", tue, 10L));
        List<RoutineSession> sessions = Collections.singletonList(
                RoutineSession.forRoutine("s1", mon, "tpl-a", cycle.id(), mon));

        AdherenceMetrics metrics = AdherenceMetrics.of(cycle, adjustments, sessions, thu);
        assertEquals(1, metrics.completedWorkouts());
        assertEquals(1, metrics.skippedWorkouts());
        assertEquals(1, metrics.honoredRestDays());
        assertEquals(1, metrics.longestStreakDays());
        // After Mon (+1), Tue SKIPPED resets to 0, Wed REST_HONORED = 1, Thu PENDING keeps 1.
        assertEquals(1, metrics.currentStreakDays());
        // Decided days: Mon (done), Tue (skipped), Wed (rest) = 3, adherent = 2 -> 67%, workout adherence = 1/2 -> 50%.
        assertEquals(Integer.valueOf(67), metrics.adherencePercent());
        assertEquals(Integer.valueOf(50), metrics.workoutAdherencePercent());

        // Evaluating RIGHT on Tuesday when Tuesday is skipped drops currentStreakDays immediately to 0.
        AdherenceMetrics rightOnSkipDay = AdherenceMetrics.of(cycle, adjustments, sessions, tue);
        assertEquals(0, rightOnSkipDay.currentStreakDays());
    }

    @Test
    public void workoutAdherenceIsNullWhenOnlyRestOrRescheduledDaysOccurred() {
        Routine cycle = threeDayCycle();
        RoutineAdjustment deferTwo = RoutineAdjustment.shift("sh", MONDAY_ANCHOR, 2, 10L);
        AdherenceMetrics onlyRescheduled = AdherenceMetrics.of(
                cycle,
                Collections.singletonList(deferTwo),
                Collections.emptyList(),
                MONDAY_ANCHOR.plusDays(1));

        assertEquals(2, onlyRescheduled.rescheduledDays());
        assertEquals(Integer.valueOf(100), onlyRescheduled.adherencePercent());
        assertNull(onlyRescheduled.workoutAdherencePercent());
    }
}
