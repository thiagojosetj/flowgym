package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "goal", indices = {@Index("owner_user_id")})
public class GoalEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "owner_user_id") @NonNull public String ownerUserId = "";
    @ColumnInfo(name = "kind") @NonNull public String kind = "";
    @ColumnInfo(name = "target") public int target;
    @ColumnInfo(name = "starts_on") @NonNull public String startsOn = "";
    @ColumnInfo(name = "ends_on") public String endsOn;
    @ColumnInfo(name = "is_active") public boolean isActive;
    @ColumnInfo(name = "created_at") public long createdAt;
    @ColumnInfo(name = "updated_at") public long updatedAt;
    @ColumnInfo(name = "deleted_at") public Long deletedAt;
    @ColumnInfo(name = "sync_status") @NonNull public SyncStatus syncStatus = SyncStatus.PENDING;
    @ColumnInfo(name = "server_version") public Long serverVersion;
}
