package io.github.thiagojosetj.gym.domain.routine;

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
}
