package io.github.thiagojosetj.gym.domain.sync;

/**
 * Synced entity types exchanged between the Android client and the REST API (docs/SYNC.md §3).
 */
public enum SyncEntityType {
    WORKOUT_TEMPLATE("workout_template", false),
    WORKOUT_SESSION("workout_session", false),
    CUSTOM_EXERCISE("custom_exercise", false),
    ROUTINE("routine", false),
    BODY_MEASUREMENT("body_measurement", false),
    GOAL("goal", false),
    USER_SETTING("user_setting", false),
    ROUTINE_ADJUSTMENT("routine_adjustment", true),
    PERSONAL_RECORD("personal_record", true),
    USER_ACHIEVEMENT("user_achievement", true);

    private final String wireName;
    private final boolean appendOnly;

    SyncEntityType(String wireName, boolean appendOnly) {
        this.wireName = wireName;
        this.appendOnly = appendOnly;
    }

    public String wireName() {
        return wireName;
    }

    public boolean isAppendOnly() {
        return appendOnly;
    }

    /** True for aggregate roots that carry a {@code server_version} column. */
    public boolean hasServerVersion() {
        return !appendOnly && this != USER_SETTING;
    }

    /** True when the server enforces strict optimistic locking by {@code baseVersion}. */
    public boolean usesOptimisticVersion() {
        return this == WORKOUT_TEMPLATE
                || this == WORKOUT_SESSION
                || this == CUSTOM_EXERCISE
                || this == ROUTINE
                || this == GOAL;
    }

    public static SyncEntityType fromWireName(String wireName) {
        if (wireName == null) {
            throw new IllegalArgumentException("wireName must not be null");
        }
        for (SyncEntityType type : values()) {
            if (type.wireName.equals(wireName)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown sync entity type: " + wireName);
    }
}
