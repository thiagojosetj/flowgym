package io.github.thiagojosetj.gym.domain.progress;

/**
 * Categories of personal records defined by PRODUCT_SPEC §10 and DATABASE.md §3.
 *
 * <p>{@link #EST_1RM} is reserved for the future estimated 1RM formula (PRODUCT_SPEC §18 Q6) and
 * is not emitted yet.
 */
public enum PersonalRecordType {
    MAX_WEIGHT,
    MAX_REPS_AT_WEIGHT,
    MAX_SET_VOLUME,
    MAX_SESSION_VOLUME,
    EST_1RM
}
