package io.github.thiagojosetj.gym.domain.routine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import io.github.thiagojosetj.gym.domain.progress.TrainingPeriod;

/**
 * Weekly-goal compliance and streak calculator (PRODUCT_SPEC ROU-05 & §12.3).
 */
public record WeeklyGoalProgress(
        int sessionsInCurrentWeek,
        int targetSessionsPerWeek,
        boolean currentWeekMet,
        boolean activeToday,
        int currentWeekStreak,
        int longestWeekStreak) {

    public static WeeklyGoalProgress evaluate(WeeklyGoal goal,
                                              List<LocalDate> completedSessionDates,
                                              LocalDate today,
                                              DayOfWeek firstDayOfWeek) {
        Objects.requireNonNull(goal, "goal is required");
        Objects.requireNonNull(today, "today is required");
        Objects.requireNonNull(firstDayOfWeek, "firstDayOfWeek is required");

        if (today.isBefore(goal.startsOn())) {
            return new WeeklyGoalProgress(
                    0, goal.targetSessionsPerWeek(), false, false, 0, 0);
        }

        LocalDate effectiveEnd = goal.endsOn() != null && goal.endsOn().isBefore(today)
                ? goal.endsOn()
                : today;
        boolean activeToday = goal.isActiveOn(today);
        List<LocalDate> safeDates = completedSessionDates == null
                ? Collections.emptyList()
                : completedSessionDates;

        TrainingPeriod firstWeek = TrainingPeriod.weekOf(goal.startsOn(), firstDayOfWeek);
        TrainingPeriod lastWeek = TrainingPeriod.weekOf(effectiveEnd, firstDayOfWeek);
        TrainingPeriod currentWeek = TrainingPeriod.weekOf(today, firstDayOfWeek);

        int longest = 0;
        int run = 0;
        int currentWeekCount = 0;
        boolean currentWeekMet = false;

        TrainingPeriod cursor = firstWeek;
        while (!cursor.from().isAfter(lastWeek.from())) {
            LocalDate windowFrom = cursor.from().isBefore(goal.startsOn())
                    ? goal.startsOn()
                    : cursor.from();
            LocalDate windowTo = cursor.to().isAfter(effectiveEnd)
                    ? effectiveEnd
                    : cursor.to();

            int count = countInRange(safeDates, windowFrom, windowTo);
            boolean met = count >= goal.targetSessionsPerWeek();
            boolean isOngoingCurrentWeek = activeToday && cursor.equals(currentWeek);

            if (cursor.equals(currentWeek)) {
                currentWeekCount = count;
                currentWeekMet = met;
            }

            if (met) {
                run++;
                if (run > longest) {
                    longest = run;
                }
            } else if (!isOngoingCurrentWeek) {
                // An ongoing week where the target can still be reached does not break
                // consecutive completed weeks from prior weeks.
                run = 0;
            }
            cursor = cursor.shifted(1);
        }

        return new WeeklyGoalProgress(
                currentWeekCount,
                goal.targetSessionsPerWeek(),
                currentWeekMet,
                activeToday,
                run,
                longest);
    }

    private static int countInRange(List<LocalDate> dates, LocalDate from, LocalDate to) {
        int count = 0;
        for (LocalDate day : dates) {
            if (day != null && !day.isBefore(from) && !day.isAfter(to)) {
                count++;
            }
        }
        return count;
    }
}
