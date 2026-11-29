package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalTime;
import java.util.Objects;

/**
 * Reminder configuration for a {@link Routine} (ROU-04, DATABASE.md §3).
 */
public record RoutineReminderConfig(
        boolean enabled,
        LocalTime reminderTime,
        int leadMinutes) {

    public RoutineReminderConfig {
        Objects.requireNonNull(reminderTime, "reminderTime is required");
        if (leadMinutes < 0 || leadMinutes > RoutineRules.MAX_REMINDER_LEAD_MINUTES) {
            throw new IllegalArgumentException(
                    "leadMinutes must be in [0, "
                            + RoutineRules.MAX_REMINDER_LEAD_MINUTES + "]");
        }
    }
}
