package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Routine adherence metrics (PRODUCT_SPEC §12.3 & Q2/Q3): tracks days where the adjusted plan was
 * met. Planned rest days and rescheduled rest days keep adherence intact; missed or skipped workouts
 * break it. Percentages are {@code null} when there are zero decided days.
 */
public record AdherenceMetrics(
        int currentStreakDays,
        int longestStreakDays,
        int completedWorkouts,
        int missedWorkouts,
        int skippedWorkouts,
        int honoredRestDays,
        int rescheduledDays,
        int extraSessions,
        int shiftAdjustmentCount,
        Integer adherencePercent,
        Integer workoutAdherencePercent) {

    public static final AdherenceMetrics NONE =
            new AdherenceMetrics(0, 0, 0, 0, 0, 0, 0, 0, 0, null, null);

    public static AdherenceMetrics of(Routine routine,
                                      List<RoutineAdjustment> adjustments,
                                      List<RoutineSession> sessions,
                                      LocalDate today) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(today, "today is required");
        if (today.isBefore(routine.anchorDate())) {
            return NONE;
        }

        List<PlannedDay> days = RoutineEngine.schedule(
                routine, adjustments, sessions, today, routine.anchorDate(), today);

        int completed = 0;
        int missed = 0;
        int skipped = 0;
        int honoredRest = 0;
        int rescheduled = 0;
        int extraSessions = 0;
        int longest = 0;
        int current = 0;

        for (PlannedDay day : days) {
            extraSessions += day.extraSessionCount();
            switch (day.status()) {
                case COMPLETED -> completed++;
                case MISSED -> missed++;
                case SKIPPED -> skipped++;
                case REST_HONORED -> honoredRest++;
                case RESCHEDULED -> rescheduled++;
                case PENDING, UPCOMING, BEFORE_ROUTINE -> {
                    // Pending today does not count as adherent or non-adherent until resolved.
                }
            }

            if (day.isAdherent()) {
                current++;
                if (current > longest) {
                    longest = current;
                }
            } else if (day.breaksAdherence()) {
                current = 0;
            }
        }

        int decidedDays = completed + honoredRest + rescheduled + missed + skipped;
        int decidedWorkouts = completed + missed + skipped;
        Integer adherencePercent = decidedDays == 0
                ? null
                : (int) Math.round(
                        (completed + honoredRest + rescheduled) * 100.0 / decidedDays);
        Integer workoutAdherencePercent = decidedWorkouts == 0
                ? null
                : (int) Math.round(completed * 100.0 / decidedWorkouts);

        int shifts = countShiftsUpTo(routine, adjustments, today);
        return new AdherenceMetrics(
                current,
                longest,
                completed,
                missed,
                skipped,
                honoredRest,
                rescheduled,
                extraSessions,
                shifts,
                adherencePercent,
                workoutAdherencePercent);
    }

    private static int countShiftsUpTo(Routine routine,
                                         List<RoutineAdjustment> adjustments,
                                         LocalDate today) {
        if (routine.kind() == RoutineKind.WEEKLY || adjustments == null) {
            return 0;
        }
        int count = 0;
        for (RoutineAdjustment adjustment : adjustments) {
            if (adjustment != null
                    && adjustment.kind() == RoutineAdjustment.Kind.SHIFT
                    && !adjustment.effectiveDate().isBefore(routine.anchorDate())
                    && !adjustment.effectiveDate().isAfter(today)) {
                count++;
            }
        }
        return count;
    }
}
