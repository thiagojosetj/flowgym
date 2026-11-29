package io.github.thiagojosetj.gym.domain.routine;

/**
 * Validation limits and string helpers for routines, goals, and reminders (PRODUCT_SPEC §12).
 */
public final class RoutineRules {

    public static final int MAX_NAME_LENGTH = 80;
    public static final int MAX_SLOT_LABEL_LENGTH = 40;
    public static final int WEEKLY_DAYS = 7;
    public static final int MAX_CYCLE_DAYS = 30;
    public static final int MAX_SHIFT_DAYS = 30;
    public static final int MIN_WEEKLY_GOAL = 1;
    public static final int MAX_WEEKLY_GOAL = 14;
    public static final int MAX_REMINDER_LEAD_MINUTES = 720;

    private RoutineRules() {
    }

    static String requireNonEmpty(String value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return trimmed;
    }

    static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
