package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "routine_adjustment", indices = {@Index("routine_id")}, foreignKeys = @ForeignKey(entity = RoutineEntity.class, parentColumns = "id", childColumns = "routine_id", onDelete = ForeignKey.CASCADE))
public class RoutineAdjustmentEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "routine_id") @NonNull public String routineId = "";
    @ColumnInfo(name = "kind") @NonNull public String kind = "";
    @ColumnInfo(name = "effective_date") @NonNull public String effectiveDate = "";
    @ColumnInfo(name = "days") public int days;
    @ColumnInfo(name = "template_id") public String templateId;
    @ColumnInfo(name = "session_id") public String sessionId;
    @ColumnInfo(name = "created_at") public long createdAt;
}
