package io.github.thiagojosetj.gym.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.row.BodyWeightRow;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

@Dao
public interface BodyWeightDao {
    @Query("SELECT m.id, m.measured_at AS measuredAt, m.local_date AS localDate, m.offset_seconds AS offsetSeconds, v.value"
            + " FROM body_measurement m JOIN body_metric_value v ON v.measurement_id = m.id"
            + " JOIN body_metric_definition d ON d.id = v.metric_id"
            + " WHERE m.owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND m.deleted_at IS NULL AND d.code = 'WEIGHT' AND d.unit = 'g'"
            + " ORDER BY m.measured_at ASC, m.id ASC")
    LiveData<List<BodyWeightRow>> observe();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertDefinition(BodyMetricDefinitionEntity definition);

    @Query("SELECT id FROM body_metric_definition WHERE code = 'WEIGHT' AND unit = 'g'")
    String weightDefinitionId();

    @Insert void insertMeasurement(BodyMeasurementEntity measurement);
    @Insert void insertValue(BodyMetricValueEntity value);

    @Query("UPDATE body_measurement SET deleted_at = :now, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL + " AND deleted_at IS NULL")
    int delete(String id, long now);
}
