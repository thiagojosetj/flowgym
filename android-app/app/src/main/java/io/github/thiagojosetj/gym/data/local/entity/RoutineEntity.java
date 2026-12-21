package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "routine", indices = {@Index("owner_user_id")})
public class RoutineEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "owner_user_id") @NonNull public String ownerUserId = "";
    @ColumnInfo(name = "name") @NonNull public String name = "";
    @ColumnInfo(name = "kind") @NonNull public String kind = "";
    @ColumnInfo(name = "anchor_date") @NonNull public String anchorDate = "";
    @ColumnInfo(name = "is_active") public boolean isActive;
    @ColumnInfo(name = "reminder_enabled") public boolean reminderEnabled;
    @ColumnInfo(name = "reminder_time") @NonNull public String reminderTime = "";
    @ColumnInfo(name = "reminder_lead_minutes") public int reminderLeadMinutes;
    @ColumnInfo(name = "created_at") public long createdAt;
    @ColumnInfo(name = "updated_at") public long updatedAt;
    @ColumnInfo(name = "deleted_at") public Long deletedAt;
    @ColumnInfo(name = "sync_status") @NonNull public SyncStatus syncStatus = SyncStatus.PENDING;
    @ColumnInfo(name = "server_version") public Long serverVersion;
}
