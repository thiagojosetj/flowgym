package io.github.thiagojosetj.gym.domain.sync;

/**
 * Pure synchronization and conflict-resolution rules (docs/SYNC.md §5 and §6).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public final class SyncConflictRules {

    private static final String CONFLICT_PREFIX = " (conflito";

    private SyncConflictRules() {
    }

    /** Returns the conflict strategy specified in docs/SYNC.md §6 for the given entity type. */
    public static ConflictStrategy strategyFor(SyncEntityType type) {
        if (type == null) {
            throw new IllegalArgumentException("type must not be null");
        }
        switch (type) {
            case WORKOUT_SESSION:
            case GOAL:
                return ConflictStrategy.SERVER_WINS_ARCHIVE_LOCAL;
            case WORKOUT_TEMPLATE:
            case CUSTOM_EXERCISE:
            case ROUTINE:
                return ConflictStrategy.CONFLICT_COPY;
            case BODY_MEASUREMENT:
                return ConflictStrategy.LWW_WITH_WARNING;
            case USER_SETTING:
                return ConflictStrategy.LWW_SILENT;
            case ROUTINE_ADJUSTMENT:
            case PERSONAL_RECORD:
            case USER_ACHIEVEMENT:
                return ConflictStrategy.APPEND_ONLY_UNION;
            default:
                throw new IllegalStateException("Unhandled sync entity type: " + type);
        }
    }

    /**
     * Builds the non-destructive conflict copy name for templates, custom exercises, or routines
     * (e.g. {@code "Push A (conflito — Pixel 9)"}). Repeated conflicts strip the previous suffix so
     * names do not grow unboundedly.
     */
    public static String conflictCopyName(String originalName, String deviceLabel) {
        String base = originalName == null ? "" : originalName.trim();
        if (base.isEmpty()) {
            base = "Cópia";
        } else {
            int marker = base.lastIndexOf(CONFLICT_PREFIX);
            if (marker > 0 && base.endsWith(")")) {
                base = base.substring(0, marker).trim();
            }
        }
        String label = deviceLabel == null ? "" : deviceLabel.trim();
        if (label.isEmpty()) {
            return base + " (conflito)";
        }
        return base + " (conflito — " + label + ")";
    }

    /**
     * A pushed aggregate may only transition to {@code SYNCED} if {@code updated_at} did not change
     * locally while the push request was in flight (docs/SYNC.md §5.1).
     */
    public static boolean shouldMarkSynced(long pushedUpdatedAt, long currentLocalUpdatedAt) {
        return pushedUpdatedAt == currentLocalUpdatedAt;
    }

    /**
     * Full resynchronization is required when the server reports cursor expiration and the client
     * already had a non-zero cursor.
     */
    public static boolean requiresFullResync(boolean serverFlag, long localCursor) {
        return serverFlag && localCursor > 0L;
    }
}
