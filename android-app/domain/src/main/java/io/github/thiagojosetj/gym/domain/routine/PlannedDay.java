package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Resolved plan and adherence status of a single calendar day for a {@link Routine}.
 */
public record PlannedDay(
        LocalDate date,
        DayKind kind,
        String templateId,
        String label,
        DayStatus status,
        boolean substituted,
        int extraSessionCount) {

    public enum DayKind {
        BEFORE_ROUTINE,
        WORKOUT,
        REST,
        RESCHEDULED_REST
    }

    public enum DayStatus {
        BEFORE_ROUTINE,
        COMPLETED,
        REST_HONORED,
        RESCHEDULED,
        PENDING,
        UPCOMING,
        MISSED,
        SKIPPED
    }

    public PlannedDay {
        Objects.requireNonNull(date, "date is required");
        Objects.requireNonNull(kind, "kind is required");
        Objects.requireNonNull(status, "status is required");
        templateId = RoutineRules.normalizeOptional(templateId);
        label = RoutineRules.normalizeOptional(label);
        if (extraSessionCount < 0) {
            throw new IllegalArgumentException("extraSessionCount must be >= 0");
        }
    }

    public boolean isWorkoutDay() {
        return kind == DayKind.WORKOUT;
    }

    public boolean isRestOrRescheduled() {
        return kind == DayKind.REST || kind == DayKind.RESCHEDULED_REST;
    }

    /** A workout already completed or explicitly skipped must retain its plan and outcome. */
    public boolean hasDecidedWorkout() {
        return status == DayStatus.COMPLETED || status == DayStatus.SKIPPED;
    }

    /** True when the day's plan was met (workout completed, rest honored, or rescheduled). */
    public boolean isAdherent() {
        return status == DayStatus.COMPLETED
                || status == DayStatus.REST_HONORED
                || status == DayStatus.RESCHEDULED;
    }

    /** True when the day broke adherence (missed or explicitly skipped, §12.3 + Q2). */
    public boolean breaksAdherence() {
        return status == DayStatus.MISSED || status == DayStatus.SKIPPED;
    }

    /** True when the day counts in decided adherence denominators (excludes pending/future/pre-anchor). */
    public boolean isDecided() {
        return isAdherent() || breaksAdherence();
    }
}
