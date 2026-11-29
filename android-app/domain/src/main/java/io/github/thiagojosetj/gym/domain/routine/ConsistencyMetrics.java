package io.github.thiagojosetj.gym.domain.routine;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.TreeSet;

import io.github.thiagojosetj.gym.domain.progress.TrainingPeriod;

/**
 * Raw factual training consistency metrics (PRODUCT_SPEC §12.3): consecutive trained calendar
 * days, sessions in the current week, and totals. Separate from routine adherence.
 */
public record ConsistencyMetrics(
        int currentDayStreak,
        int longestDayStreak,
        int sessionsInCurrentWeek,
        int totalTrainedDays,
        int totalSessions) {

    public static final ConsistencyMetrics EMPTY = new ConsistencyMetrics(0, 0, 0, 0, 0);

    public static ConsistencyMetrics of(List<LocalDate> completedSessionDates,
                                          LocalDate today,
                                          DayOfWeek firstDayOfWeek) {
        Objects.requireNonNull(today, "today is required");
        Objects.requireNonNull(firstDayOfWeek, "firstDayOfWeek is required");
        if (completedSessionDates == null || completedSessionDates.isEmpty()) {
            return EMPTY;
        }

        TrainingPeriod currentWeek = TrainingPeriod.weekOf(today, firstDayOfWeek);
        NavigableSet<LocalDate> distinctDays = new TreeSet<>();
        int totalSessions = 0;
        int sessionsInCurrentWeek = 0;

        for (LocalDate day : completedSessionDates) {
            if (day == null || day.isAfter(today)) {
                continue;
            }
            distinctDays.add(day);
            totalSessions++;
            if (currentWeek.contains(day)) {
                sessionsInCurrentWeek++;
            }
        }

        if (distinctDays.isEmpty()) {
            return EMPTY;
        }

        int longest = computeLongestDayStreak(distinctDays);
        int current = computeCurrentDayStreak(distinctDays, today);
        return new ConsistencyMetrics(
                current, longest, sessionsInCurrentWeek, distinctDays.size(), totalSessions);
    }

    private static int computeLongestDayStreak(NavigableSet<LocalDate> distinctDays) {
        int longest = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate day : distinctDays) {
            if (previous != null && day.equals(previous.plusDays(1))) {
                run++;
            } else {
                run = 1;
            }
            if (run > longest) {
                longest = run;
            }
            previous = day;
        }
        return longest;
    }

    private static int computeCurrentDayStreak(NavigableSet<LocalDate> distinctDays,
                                               LocalDate today) {
        // If today has no finished workout yet, an unbroken run ending yesterday stays active.
        LocalDate anchor = distinctDays.contains(today) ? today : today.minusDays(1);
        int current = 0;
        LocalDate cursor = anchor;
        while (distinctDays.contains(cursor)) {
            current++;
            cursor = cursor.minusDays(1);
        }
        return current;
    }
}
