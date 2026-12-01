package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Preserved conflict record or non-silent sync warning (docs/SYNC.md §6).
 *
 * <p>For completed sessions and goals, the server version becomes canonical and the losing local
 * JSON snapshot is archived here so no training data is ever discarded silently. For templates,
 * custom exercises, routines, and body-measurement LWW overwrites, this records a visible summary
 * until the user acknowledges it.
 */
@Entity(
        tableName = "sync_conflict",
        indices = {
                @Index("owner_user_id"),
                @Index({"owner_user_id", "resolved_at"})
        })
public class SyncConflictEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "owner_user_id")
    public String ownerUserId = "";

    @NonNull
    @ColumnInfo(name = "entity_type")
    public String entityType = "";

    @NonNull
    @ColumnInfo(name = "entity_id")
    public String entityId = "";

    @NonNull
    public String strategy = "";

    @Nullable
    @ColumnInfo(name = "local_payload")
    public String localPayload;

    @Nullable
    @ColumnInfo(name = "server_version")
    public Long serverVersion;

    @NonNull
    public String summary = "";

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @Nullable
    @ColumnInfo(name = "resolved_at")
    public Long resolvedAt;
}
