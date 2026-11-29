package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Pure policy computing the next reminder trigger time from the adjusted routine schedule (ROU-04).
 */
public final class RoutineReminderPolicy {

    public record NextReminder(
            LocalDate workoutDate,
            String templateId,
            String label,
            LocalDateTime triggerAt) {
    }

    private RoutineReminderPolicy() {
    }

    public static NextReminder nextReminder(Routine routine,
                                            List<RoutineAdjustment> adjustments,
                                            List<RoutineSession> sessions,
                                            RoutineReminderConfig config,
                                            LocalDateTime now) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(config, "config is required");
        Objects.requireNonNull(now, "now is required");
        if (!config.enabled()) {
            return null;
        }

        LocalDate today = now.toLocalDate();
        int horizonDays = Math.max(
                routine.cycleLength() + RoutineRules.MAX_SHIFT_DAYS + 7, 60);
        LocalDate from = today.isBefore(routine.anchorDate()) ? routine.anchorDate() : today;
        LocalDate to = from.plusDays(horizonDays);

        List<PlannedDay> days = RoutineEngine.schedule(
                routine, adjustments, sessions, today, from, to);

        for (PlannedDay day : days) {
            if (!day.isWorkoutDay()) {
                continue;
            }
            if (day.status() != PlannedDay.DayStatus.PENDING
                    && day.status() != PlannedDay.DayStatus.UPCOMING) {
                continue;
            }
            LocalDateTime triggerAt = LocalDateTime.of(day.date(), config.reminderTime())
                    .minusMinutes(config.leadMinutes());
            if (triggerAt.isAfter(now)) {
                return new NextReminder(
                        day.date(), day.templateId(), day.label(), triggerAt);
            }
        }
        return null;
    }
}
