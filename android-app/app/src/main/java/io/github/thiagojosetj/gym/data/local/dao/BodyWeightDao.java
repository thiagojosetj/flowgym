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
import io.github.thiagojosetj.gym.data.local.row.BodyCompositionRow;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

@Dao
public interface BodyWeightDao {
    @Query("SELECT m.id, m.measured_at AS measuredAt, m.offset_seconds AS offsetSeconds,"
            + " d.code, d.unit, v.value FROM body_measurement m"
            + " LEFT JOIN body_metric_value v ON v.measurement_id = m.id"
            + " LEFT JOIN body_metric_definition d ON d.id = v.metric_id"
            + " WHERE m.owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND m.source = 'MANUAL_COMPOSITION' AND m.deleted_at IS NULL"
            + " ORDER BY m.measured_at DESC, m.id DESC, d.sort_order, d.id")
    LiveData<List<BodyCompositionRow>> observeComposition();

    @Query("SELECT id FROM body_metric_definition WHERE code = :code AND unit = :unit")
    String definitionId(String code, String unit);

    @Query("UPDATE body_measurement SET deleted_at = :now, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND source = 'MANUAL_COMPOSITION' AND deleted_at IS NULL")
    int deleteComposition(String id, long now);

    @Query("SELECT m.id, m.measured_at AS measuredAt, m.local_date AS localDate,"
            + " m.offset_seconds AS offsetSeconds, m.source, v.value"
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
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND source = 'MANUAL' AND deleted_at IS NULL")
    int delete(String id, long now);
}
