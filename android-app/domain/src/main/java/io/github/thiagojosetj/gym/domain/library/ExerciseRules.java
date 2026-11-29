package io.github.thiagojosetj.gym.domain.library;

/** Limits for custom exercises (PRODUCT_SPEC LIB-06). Generous, but they stop runaway input. */
public final class ExerciseRules {

    public static final int MAX_NAME_LENGTH = 80;
    public static final int MAX_ALIASES_LENGTH = 200;
    public static final int MAX_DESCRIPTION_LENGTH = 500;
    public static final int MAX_INSTRUCTIONS_LENGTH = 2000;
    public static final int MAX_TIPS_LENGTH = 1000;
    public static final int MAX_COMMON_MISTAKES_LENGTH = 1000;
    public static final int MAX_NOTES_LENGTH = 1000;
    public static final int MAX_PRIMARY_MUSCLES = 5;
    public static final int MAX_SECONDARY_MUSCLES = 10;
    public static final int MAX_EQUIPMENT = 5;
    public static final int MIN_IMPLEMENT_COUNT = 1;
    public static final int MAX_IMPLEMENT_COUNT = 2;

    private ExerciseRules() {
    }
}
