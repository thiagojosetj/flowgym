package io.github.thiagojosetj.gym.domain.sharing;

/**
 * Kind of shareable training artifact (PRODUCT_SPEC §14, ADR-0047).
 *
 * <p>Persisted by {@link #name()}: never rename constants.
 */
public enum ShareKind {
    WORKOUT_TEMPLATE,
    ROUTINE
}
