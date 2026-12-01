package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.progress.PersonalRecordType;

/**
 * One personal-record milestone derived from completed sessions (PRODUCT_SPEC §10, DATABASE.md §3).
 *
 * <p>Derived, append-only history: rows are inserted when a finished session sets a baseline or
 * beats a previous record, and recalculated per exercise if a session is soft-deleted from history.
 */
@Entity(
        tableName = "personal_record",
        foreignKeys = {
                @ForeignKey(
                        entity = ExerciseEntity.class,
                        parentColumns = "id",
                        childColumns = "exercise_id",
                        onDelete = ForeignKey.NO_ACTION),
                @ForeignKey(
                        entity = WorkoutSessionEntity.class,
                        parentColumns = "id",
                        childColumns = "session_id",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(
                        entity = SetLogEntity.class,
                        parentColumns = "id",
                        childColumns = "set_log_id",
                        onDelete = ForeignKey.SET_NULL)
        },
        indices = {
                @Index("owner_user_id"),
                @Index({"owner_user_id", "exercise_id"}),
                @Index("exercise_id"),
                @Index("session_id"),
                @Index("set_log_id")
        })
public class PersonalRecordEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "owner_user_id")
    public String ownerUserId = "";

    @NonNull
    @ColumnInfo(name = "exercise_id")
    public String exerciseId = "";

    @NonNull
    @ColumnInfo(name = "record_type")
    public PersonalRecordType recordType = PersonalRecordType.MAX_WEIGHT;

    public long value;

    @Nullable
    @ColumnInfo(name = "weight_g")
    public Long weightGrams;

    @Nullable
    public Integer reps;

    @NonNull
    @ColumnInfo(name = "load_basis")
    public LoadBasis loadBasis = LoadBasis.TOTAL;

    @NonNull
    @ColumnInfo(name = "session_id")
    public String sessionId = "";

    @Nullable
    @ColumnInfo(name = "set_log_id")
    public String setLogId;

    @ColumnInfo(name = "achieved_at")
    public long achievedAt;

    @ColumnInfo(name = "is_baseline")
    public boolean isBaseline;

    @NonNull
    @ColumnInfo(name = "sync_status", defaultValue = "'PENDING'")
    public SyncStatus syncStatus = SyncStatus.PENDING;
}
