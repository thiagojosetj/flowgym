package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "body_metric_definition", indices = @Index(value = "code", unique = true))
public class BodyMetricDefinitionEntity {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String code = "";
    @NonNull public String name = "";
    @NonNull public String unit = "";
    @androidx.room.ColumnInfo(name = "sort_order") public int sortOrder;
}
