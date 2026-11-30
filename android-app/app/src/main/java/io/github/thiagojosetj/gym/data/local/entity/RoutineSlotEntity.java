package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One planned day inside a {@link RoutineEntity}: workout template or rest day ({@code templateId == null}).
 */
@Entity(
        tableName = "routine_slot",
        foreignKeys = @ForeignKey(
                entity = RoutineEntity.class,
                parentColumns = "id",
                childColumns = "routine_id",
                onDelete = ForeignKey.CASCADE),
        indices = {
                @Index("routine_id"),
                @Index(value = {"routine_id", "day_index"}, unique = true)
        })
public class RoutineSlotEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "routine_id")
    public String routineId = "";

    @ColumnInfo(name = "day_index")
    public int dayIndex;

    /** Template to train on this slot, or null for planned rest. No FK: templates soft-delete independently. */
    @Nullable
    @ColumnInfo(name = "template_id")
    public String templateId;

    @Nullable
    public String label;
}
