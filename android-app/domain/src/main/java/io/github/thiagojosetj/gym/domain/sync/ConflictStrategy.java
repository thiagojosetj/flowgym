package io.github.thiagojosetj.gym.domain.sync;

/**
 * Conflict resolution policy per synced type (docs/SYNC.md §6).
 */
public enum ConflictStrategy {
    /** Server version becomes canonical; local losing copy is archived in {@code sync_conflict}. */
    SERVER_WINS_ARCHIVE_LOCAL,
    /** Server version becomes canonical; local version is duplicated with a new UUID and suffix. */
    CONFLICT_COPY,
    /** Server accepts LWW overwrite, returning a warning archived for visibility. */
    LWW_WITH_WARNING,
    /** Last-write-wins by key using server timestamp, without user-facing conflict copy. */
    LWW_SILENT,
    /** Immutable append-only event merged by UUID union. */
    APPEND_ONLY_UNION
}
