package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.thiagojosetj.gym.domain.routine.RoutineKind;

/**
 * Weekly or cyclic training routine aggregate root (PRODUCT_SPEC §12.1, DATABASE.md §2e).
 */
@Entity(
        tableName = "routine",
        indices = {
                @Index("owner_user_id"),
                @Index({"owner_user_id", "is_active"})
        })
public class RoutineEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "owner_user_id")
    public String ownerUserId = "";

    @NonNull
    public String name = "";

    @NonNull
    public RoutineKind kind = RoutineKind.WEEKLY;

    /** ISO date ("YYYY-MM-DD") anchoring weekly or N-day cycle evaluation. */
    @NonNull
    @ColumnInfo(name = "anchor_date")
    public String anchorDate = "";

    @ColumnInfo(name = "is_active")
    public boolean isActive;

    @ColumnInfo(name = "reminder_enabled")
    public boolean reminderEnabled;

    /** ISO local time ("HH:mm"). */
    @NonNull
    @ColumnInfo(name = "reminder_time")
    public String reminderTime = "07:00";

    @ColumnInfo(name = "reminder_lead_minutes")
    public int reminderLeadMinutes;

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
