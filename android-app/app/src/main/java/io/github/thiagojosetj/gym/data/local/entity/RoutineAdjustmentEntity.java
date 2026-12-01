package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.thiagojosetj.gym.domain.routine.RoutineAdjustment;

/**
 * Append-only routine adjustment event (SHIFT, SKIP, or SUBSTITUTE — PRODUCT_SPEC §12.2).
 */
@Entity(
        tableName = "routine_adjustment",
        foreignKeys = {
                @ForeignKey(
                        entity = RoutineEntity.class,
                        parentColumns = "id",
                        childColumns = "routine_id",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(
                        entity = WorkoutSessionEntity.class,
                        parentColumns = "id",
                        childColumns = "session_id",
                        onDelete = ForeignKey.SET_NULL)
        },
        indices = {
                @Index("routine_id"),
                @Index({"routine_id", "effective_date"}),
                @Index("session_id")
        })
public class RoutineAdjustmentEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "routine_id")
    public String routineId = "";

    @NonNull
    public RoutineAdjustment.Kind kind = RoutineAdjustment.Kind.SKIP;

    /** ISO local date ("YYYY-MM-DD") from which this adjustment takes effect. */
    @NonNull
    @ColumnInfo(name = "effective_date")
    public String effectiveDate = "";

    /** Signed shift in days (+k postpones, -k advances); 0 for SKIP and SUBSTITUTE. */
    public int days;

    @Nullable
    @ColumnInfo(name = "template_id")
    public String templateId;

    @Nullable
    @ColumnInfo(name = "session_id")
    public String sessionId;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @NonNull
    @ColumnInfo(name = "sync_status", defaultValue = "'PENDING'")
    public SyncStatus syncStatus = SyncStatus.PENDING;
}
