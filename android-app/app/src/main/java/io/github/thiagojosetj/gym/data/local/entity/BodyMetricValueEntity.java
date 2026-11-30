package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One metric value recorded under a {@link BodyMeasurementEntity} (key-value model for PRG-05 and
 * future bioimpedance metrics).
 */
@Entity(
        tableName = "body_metric_value",
        foreignKeys = {
                @ForeignKey(
                        entity = BodyMeasurementEntity.class,
                        parentColumns = "id",
                        childColumns = "measurement_id",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(
                        entity = BodyMetricDefinitionEntity.class,
                        parentColumns = "id",
                        childColumns = "metric_id",
                        onDelete = ForeignKey.NO_ACTION)
        },
        indices = {
                @Index("measurement_id"),
                @Index("metric_id"),
                @Index(value = {"measurement_id", "metric_id"}, unique = true)
        })
public class BodyMetricValueEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "measurement_id")
    public String measurementId = "";

    @NonNull
    @ColumnInfo(name = "metric_id")
    public String metricId = "";

    public double value;
}
