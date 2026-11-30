package io.github.thiagojosetj.gym.domain.body;

/**
 * Change between the latest body weight measurement and the one immediately before it.
 *
 * <p>Reports direction neutrally without judging whether gaining or losing weight is good or bad.
 */
public record BodyWeightDelta(long currentGrams, long previousGrams, long deltaGrams,
                              Direction direction) {

    public enum Direction {
        UP, DOWN, UNCHANGED
    }

    public static BodyWeightDelta between(long currentGrams, long previousGrams) {
        long delta = currentGrams - previousGrams;
        Direction direction = delta > 0L ? Direction.UP
                : delta < 0L ? Direction.DOWN : Direction.UNCHANGED;
        return new BodyWeightDelta(currentGrams, previousGrams, delta, direction);
    }
}
