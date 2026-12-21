package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "routine_slot", indices = {@Index("routine_id")}, foreignKeys = @ForeignKey(entity = RoutineEntity.class, parentColumns = "id", childColumns = "routine_id", onDelete = ForeignKey.CASCADE))
public class RoutineSlotEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "routine_id") @NonNull public String routineId = "";
    @ColumnInfo(name = "day_index") public int dayIndex;
    @ColumnInfo(name = "template_id") public String templateId;
    @ColumnInfo(name = "label") public String label;
}
