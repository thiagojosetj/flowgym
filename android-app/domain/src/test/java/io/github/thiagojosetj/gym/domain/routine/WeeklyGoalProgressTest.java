package io.github.thiagojosetj.gym.domain.routine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class WeeklyGoalProgressTest {

    @Test
    public void validationRejectsOutOfRangeTargetAndInvertedDates() {
        LocalDate start = LocalDate.of(2026, 9, 21);
        assertThrows(IllegalArgumentException.class, () -> new WeeklyGoal("g1", 0, start, null));
        assertThrows(IllegalArgumentException.class, () -> new WeeklyGoal("g2", 15, start, null));
        assertThrows(IllegalArgumentException.class, () ->
                new WeeklyGoal("g3", 3, start, start.minusDays(1)));
    }

    @Test
    public void ongoingCurrentWeekPreservesStreakWhileMissedCompletedWeekResetsIt() {
        // Goal starts Wednesday Sep 9, target = 3 sessions/week (Monday..Sunday weeks).
        WeeklyGoal goal = new WeeklyGoal("g1", 3, LocalDate.of(2026, 9, 9), null);
        LocalDate today = LocalDate.of(2026, 9, 22); // Tuesday of week 3 (Sep 21..Sep 27)

        List<LocalDate> sessions = Arrays.asList(
                // Sep 7 & 8 are BEFORE goal.startsOn (Sep 9) and must NOT count for week 1!
                LocalDate.of(2026, 9, 7),
                LocalDate.of(2026, 9, 8),
                // Week 1 (Sep 9..13): 3 sessions -> MET.
                LocalDate.of(2026, 9, 9),
                LocalDate.of(2026, 9, 11),
                LocalDate.of(2026, 9, 12),
                // Week 2 (Sep 14..20): 3 sessions -> MET.
                LocalDate.of(2026, 9, 14),
                LocalDate.of(2026, 9, 16),
                LocalDate.of(2026, 9, 18),
                // Current week 3 (Sep 21..27): 1 session so far on Sep 21.
                LocalDate.of(2026, 9, 21));

        WeeklyGoalProgress progress = WeeklyGoalProgress.evaluate(
                goal, sessions, today, DayOfWeek.MONDAY);
        assertTrue(progress.activeToday());
        assertEquals(1, progress.sessionsInCurrentWeek());
        assertFalse(progress.currentWeekMet());
        assertEquals(2, progress.currentWeekStreak());
        assertEquals(2, progress.longestWeekStreak());

        // Adding 2 more sessions in current week advances streak to 3.
        List<LocalDate> metThreeWeeks = Arrays.asList(
                LocalDate.of(2026, 9, 9), LocalDate.of(2026, 9, 11), LocalDate.of(2026, 9, 12),
                LocalDate.of(2026, 9, 14), LocalDate.of(2026, 9, 16), LocalDate.of(2026, 9, 18),
                LocalDate.of(2026, 9, 21), LocalDate.of(2026, 9, 22), LocalDate.of(2026, 9, 22));
        WeeklyGoalProgress threeWeeks = WeeklyGoalProgress.evaluate(
                goal, metThreeWeeks, today, DayOfWeek.MONDAY);
        assertTrue(threeWeeks.currentWeekMet());
        assertEquals(3, threeWeeks.currentWeekStreak());
        assertEquals(3, threeWeeks.longestWeekStreak());

        // Removing a session from Week 2 breaks streak down to 1 (only current week if met, or 0 if not met).
        List<LocalDate> missedWeekTwo = Arrays.asList(
                LocalDate.of(2026, 9, 9), LocalDate.of(2026, 9, 11), LocalDate.of(2026, 9, 12),
                LocalDate.of(2026, 9, 14), LocalDate.of(2026, 9, 16),
                LocalDate.of(2026, 9, 21));
        WeeklyGoalProgress reset = WeeklyGoalProgress.evaluate(
                goal, missedWeekTwo, today, DayOfWeek.MONDAY);
        assertEquals(0, reset.currentWeekStreak());
        assertEquals(1, reset.longestWeekStreak());
    }

    @Test
    public void endedGoalStopsCountingAfterEndsOnAndRespectsBeforeStart() {
        LocalDate start = LocalDate.of(2026, 9, 7);
        LocalDate end = LocalDate.of(2026, 9, 13);
        WeeklyGoal goal = new WeeklyGoal("g-ended", 2, start, end);

        WeeklyGoalProgress before = WeeklyGoalProgress.evaluate(
                goal, Collections.singletonList(start), start.minusDays(1), DayOfWeek.MONDAY);
        assertFalse(before.activeToday());
        assertEquals(0, before.currentWeekStreak());

        // Session on Sep 14 (after endsOn) must NOT rescue the ended goal.
        WeeklyGoalProgress after = WeeklyGoalProgress.evaluate(
                goal,
                Arrays.asList(LocalDate.of(2026, 9, 8), LocalDate.of(2026, 9, 14)),
                LocalDate.of(2026, 9, 15),
                DayOfWeek.MONDAY);
        assertFalse(after.activeToday());
        assertFalse(after.currentWeekMet());
        assertEquals(0, after.currentWeekStreak());
    }

    @Test
    public void sessionsEarlierInFirstWeekBeforeStartsOnDoNotCountTowardGoal() {
        // Goal starts Wednesday Sep 9 (week Sep 7..13). Sep 7 & 8 happen before startsOn and must
        // NOT combine with Sep 9 & 11 (2 eligible sessions) to satisfy a 3-session weekly target.
        WeeklyGoal goal = new WeeklyGoal("g-clip", 3, LocalDate.of(2026, 9, 9), null);
        WeeklyGoalProgress week1 = WeeklyGoalProgress.evaluate(
                goal,
                Arrays.asList(
                        LocalDate.of(2026, 9, 7),
                        LocalDate.of(2026, 9, 8),
                        LocalDate.of(2026, 9, 9),
                        LocalDate.of(2026, 9, 11)),
                LocalDate.of(2026, 9, 13),
                DayOfWeek.MONDAY);
        assertEquals(2, week1.sessionsInCurrentWeek());
        assertFalse(week1.currentWeekMet());
        assertEquals(0, week1.longestWeekStreak());
    }
}
