package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "body_measurement", indices = {
        @Index("owner_user_id"), @Index(value = {"owner_user_id", "local_date"})})
public class BodyMeasurementEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "owner_user_id") @NonNull public String ownerUserId = "";
    @ColumnInfo(name = "measured_at") public long measuredAt;
    @ColumnInfo(name = "offset_seconds") public int offsetSeconds;
    @ColumnInfo(name = "local_date") @NonNull public String localDate = "";
    @NonNull public String source = "MANUAL";
    @ColumnInfo(name = "device_name") public String deviceName;
    public String notes;
    @ColumnInfo(name = "created_at") public long createdAt;
    @ColumnInfo(name = "updated_at") public long updatedAt;
    @ColumnInfo(name = "deleted_at") public Long deletedAt;
    @ColumnInfo(name = "sync_status") @NonNull public SyncStatus syncStatus = SyncStatus.PENDING;
    @ColumnInfo(name = "server_version") public Long serverVersion;
}
