package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "body_metric_value", foreignKeys = {
        @ForeignKey(entity = BodyMeasurementEntity.class, parentColumns = "id",
                childColumns = "measurement_id", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = BodyMetricDefinitionEntity.class, parentColumns = "id", childColumns = "metric_id")
}, indices = {@Index(value = {"measurement_id", "metric_id"}, unique = true), @Index("metric_id")})
public class BodyMetricValueEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "measurement_id") @NonNull public String measurementId = "";
    @ColumnInfo(name = "metric_id") @NonNull public String metricId = "";
    public double value;
}
