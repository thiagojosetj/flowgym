package io.github.thiagojosetj.gym.domain.routine;

import java.time.LocalDate;

/**
 * Home-screen summary of today's routine state, the next workout, and valid actions (ROU-03).
 */
public record NextWorkoutSummary(
        PlannedDay todayPlan,
        PlannedDay nextWorkout,
        int daysUntilNextWorkout,
        boolean canAdvance,
        boolean canReschedule,
        boolean canSkip) {
    public LocalDate shiftDate() {
        return todayPlan.hasDecidedWorkout() ? todayPlan.date().plusDays(1) : todayPlan.date();
    }

    public int daysUntilNextWorkoutFromShiftDate() {
        return daysUntilNextWorkout - (todayPlan.hasDecidedWorkout() ? 1 : 0);
    }
}
