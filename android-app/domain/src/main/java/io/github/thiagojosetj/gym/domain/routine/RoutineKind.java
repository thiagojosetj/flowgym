package io.github.thiagojosetj.gym.domain.routine;

/**
 * Schedule structure of a routine (PRODUCT_SPEC §12.1).
 *
 * <ul>
 *   <li>{@link #WEEKLY}: fixed slot per day of week (0 = Monday .. 6 = Sunday); never shifts.
 *   <li>{@link #CYCLE}: N-day repeating sequence from an anchor date, independent of weekday.
 * </ul>
 */
public enum RoutineKind {
    WEEKLY,
    CYCLE
}
