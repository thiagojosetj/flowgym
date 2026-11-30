package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.thiagojosetj.gym.domain.routine.GoalKind;

/**
 * Training goal aggregate root (ROU-05, DATABASE.md §2e).
 */
@Entity(
        tableName = "goal",
        indices = {
                @Index("owner_user_id"),
                @Index({"owner_user_id", "is_active"})
        })
public class GoalEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "owner_user_id")
    public String ownerUserId = "";

    @NonNull
    public GoalKind kind = GoalKind.SESSIONS_PER_WEEK;

    public int target;

    /** ISO local date ("YYYY-MM-DD"). */
    @NonNull
    @ColumnInfo(name = "starts_on")
    public String startsOn = "";

    /** Inclusive end ISO local date ("YYYY-MM-DD"), or null for open-ended goal. */
    @Nullable
    @ColumnInfo(name = "ends_on")
    public String endsOn;

    @ColumnInfo(name = "is_active")
    public boolean isActive;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;

    @Nullable
    @ColumnInfo(name = "deleted_at")
    public Long deletedAt;

    @NonNull
    @ColumnInfo(name = "sync_status")
    public SyncStatus syncStatus = SyncStatus.PENDING;

    @Nullable
    @ColumnInfo(name = "server_version")
    public Long serverVersion;
}
