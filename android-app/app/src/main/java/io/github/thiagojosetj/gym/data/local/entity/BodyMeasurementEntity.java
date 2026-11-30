package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.thiagojosetj.gym.domain.body.BodyWeightRules;

/**
 * Aggregate root for a body measurement session (PRG-05 in v5; bioimpedance in Phase 11).
 *
 * <p>Uses soft deletion ({@code deleted_at}) and aggregate sync fields so measurements sync like
 * templates and sessions.
 */
@Entity(
        tableName = "body_measurement",
        indices = {@Index("owner_user_id"), @Index({"owner_user_id", "local_date"})})
public class BodyMeasurementEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "owner_user_id")
    public String ownerUserId = "";

    @ColumnInfo(name = "measured_at")
    public long measuredAt;

    /** ISO calendar day lived by the user ("2026-09-21"). */
    @NonNull
    @ColumnInfo(name = "local_date")
    public String localDate = "";

    @NonNull
    public String source = BodyWeightRules.SOURCE_MANUAL;

    @Nullable
    @ColumnInfo(name = "device_name")
    public String deviceName;

    @Nullable
    public String notes;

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
