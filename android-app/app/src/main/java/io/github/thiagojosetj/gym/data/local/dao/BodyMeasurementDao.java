package io.github.thiagojosetj.gym.data.local.dao;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.row.BodyMetricValueRow;
import io.github.thiagojosetj.gym.data.local.row.BodyWeightRow;

@Dao
public abstract class BodyMeasurementDao {

    @Query("SELECT m.id AS id, m.local_date AS localDate, m.measured_at AS measuredAt,"
            + " m.notes AS notes, v.value AS value"
            + " FROM body_measurement m"
            + " JOIN body_metric_value v ON v.measurement_id = m.id"
            + " JOIN body_metric_definition d ON d.id = v.metric_id"
            + " WHERE d.code = '" + BodyMetricDefinitionEntity.CODE_BODY_WEIGHT + "'"
            + " AND m.owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND m.deleted_at IS NULL"
            + " ORDER BY m.local_date ASC, m.measured_at ASC, m.id ASC")
    public abstract LiveData<List<BodyWeightRow>> observeBodyWeights();

    @Query("SELECT m.id AS measurementId, d.code AS metricCode, v.value AS value"
            + " FROM body_metric_value v"
            + " JOIN body_measurement m ON m.id = v.measurement_id"
            + " JOIN body_metric_definition d ON d.id = v.metric_id"
            + " WHERE d.code != '" + BodyMetricDefinitionEntity.CODE_BODY_WEIGHT + "'"
            + " AND m.owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND m.deleted_at IS NULL"
            + " ORDER BY m.local_date ASC, m.measured_at ASC, d.sort_order ASC")
    public abstract List<BodyMetricValueRow> findExtraMetricValuesForCurrentUser();

    @Query("SELECT * FROM body_metric_definition ORDER BY sort_order ASC, code ASC")
    public abstract List<BodyMetricDefinitionEntity> findAllDefinitions();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract void insertDefinitionIfAbsent(BodyMetricDefinitionEntity definition);

    @Query("DELETE FROM body_metric_value WHERE measurement_id = :measurementId AND metric_id != :bodyWeightMetricId")
    public abstract void deleteExtraMetricValues(String measurementId, String bodyWeightMetricId);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertMeasurement(BodyMeasurementEntity measurement);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertMetricValue(BodyMetricValueEntity value);

    @Query("UPDATE body_measurement"
            + " SET local_date = :localDate, notes = :notes, updated_at = :now, sync_status = :syncStatus"
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND deleted_at IS NULL")
    public abstract int updateMeasurement(String id, String localDate, @Nullable String notes,
                                          long now, SyncStatus syncStatus);

    @Query("UPDATE body_metric_value SET value = :value"
            + " WHERE measurement_id = :measurementId AND metric_id = :metricId")
    public abstract int updateMetricValue(String measurementId, String metricId, double value);

    @Query("UPDATE body_measurement"
            + " SET deleted_at = :now, updated_at = :now, sync_status = :syncStatus"
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND deleted_at IS NULL")
    public abstract int softDelete(String id, long now, SyncStatus syncStatus);
}
