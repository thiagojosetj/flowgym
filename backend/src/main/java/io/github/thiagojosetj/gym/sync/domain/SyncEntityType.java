package io.github.thiagojosetj.gym.sync.domain;

import io.github.thiagojosetj.gym.shared.domain.DomainException;
import org.springframework.http.HttpStatus;

public enum SyncEntityType {
    WORKOUT_TEMPLATE("workout_template", false, true),
    WORKOUT_SESSION("workout_session", false, true),
    CUSTOM_EXERCISE("custom_exercise", false, true),
    ROUTINE("routine", false, true),
    BODY_MEASUREMENT("body_measurement", false, false),
    GOAL("goal", false, true),
    USER_SETTING("user_setting", false, false),
    ROUTINE_ADJUSTMENT("routine_adjustment", true, false),
    PERSONAL_RECORD("personal_record", true, false),
    USER_ACHIEVEMENT("user_achievement", true, false);

    private final String wireName;
    private final boolean appendOnly;
    private final boolean strictOptimistic;

    SyncEntityType(String wireName, boolean appendOnly, boolean strictOptimistic) {
        this.wireName = wireName;
        this.appendOnly = appendOnly;
        this.strictOptimistic = strictOptimistic;
    }

    public String wireName() {
        return wireName;
    }

    public boolean isAppendOnly() {
        return appendOnly;
    }

    public boolean isStrictOptimistic() {
        return strictOptimistic;
    }

    public static SyncEntityType fromWireName(String wireName) {
        if (wireName != null) {
            for (SyncEntityType type : values()) {
                if (type.wireName.equals(wireName)) {
                    return type;
                }
            }
        }
        throw new DomainException(
                HttpStatus.BAD_REQUEST,
                "UNKNOWN_ENTITY_TYPE",
                "Unsupported sync entity type: " + wireName);
    }
}
