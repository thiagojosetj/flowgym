package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Weekly session-count goal (ROU-05, DATABASE.md §3 {@code goal}).
 */
public record WeeklyGoal(
        String id,
        int targetSessionsPerWeek,
        LocalDate startsOn,
        LocalDate endsOn) {

    public WeeklyGoal {
        id = RoutineRules.requireNonEmpty(id, "id");
        if (targetSessionsPerWeek < RoutineRules.MIN_WEEKLY_GOAL
                || targetSessionsPerWeek > RoutineRules.MAX_WEEKLY_GOAL) {
            throw new IllegalArgumentException(
                    "targetSessionsPerWeek must be in ["
                            + RoutineRules.MIN_WEEKLY_GOAL + ", "
                            + RoutineRules.MAX_WEEKLY_GOAL + "]");
        }
        Objects.requireNonNull(startsOn, "startsOn is required");
        if (endsOn != null && endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("endsOn must not be before startsOn");
        }
    }

    public boolean isActiveOn(LocalDate date) {
        Objects.requireNonNull(date, "date is required");
        return !date.isBefore(startsOn) && (endsOn == null || !date.isAfter(endsOn));
    }
}
