package io.github.thiagojosetj.gym.data.local.dao;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.row.DashboardTriggerRow;
import io.github.thiagojosetj.gym.data.local.row.RoutineSessionRow;
import io.github.thiagojosetj.gym.data.local.row.TemplateNameRow;

/**
 * Persistence for training routines, daily slots, and append-only adjustments (PRODUCT_SPEC §12).
 */
@Dao
public interface RoutineDao {

    String MINE_ROUTINE_SQL = "owner_user_id = " + CURRENT_USER_ID_SQL + " AND deleted_at IS NULL";

    @Query("SELECT * FROM routine WHERE " + MINE_ROUTINE_SQL
            + " ORDER BY is_active DESC, updated_at DESC, id ASC")
    LiveData<List<RoutineEntity>> observeRoutines();

    @Query("SELECT * FROM routine WHERE " + MINE_ROUTINE_SQL
            + " ORDER BY is_active DESC, updated_at DESC, id ASC")
    List<RoutineEntity> findRoutines();

    @Nullable
    @Query("SELECT * FROM routine WHERE id = :routineId AND " + MINE_ROUTINE_SQL)
    RoutineEntity findById(String routineId);

    @Nullable
    @Query("SELECT * FROM routine WHERE " + MINE_ROUTINE_SQL
            + " AND is_active = 1 ORDER BY updated_at DESC LIMIT 1")
    RoutineEntity findActive();

    @Query("SELECT * FROM routine_slot WHERE routine_id = :routineId ORDER BY day_index ASC")
    List<RoutineSlotEntity> findSlots(String routineId);

    @Query("SELECT * FROM routine_adjustment WHERE routine_id = :routineId"
            + " ORDER BY effective_date ASC, created_at ASC, id ASC")
    List<RoutineAdjustmentEntity> findAdjustments(String routineId);

    @Query("SELECT s.id AS sessionId, s.local_date AS localDate, s.template_id AS templateId,"
            + " s.routine_id AS routineId, s.routine_date AS routineDate"
            + " FROM workout_session s WHERE s.owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND s.deleted_at IS NULL AND s.status = 'COMPLETED'"
            + " ORDER BY s.local_date ASC, s.started_at ASC")
    List<RoutineSessionRow> findCompletedRoutineSessions();

    @Query("SELECT id, name, archived_at AS archivedAt, deleted_at AS deletedAt"
            + " FROM workout_template WHERE owner_user_id = " + CURRENT_USER_ID_SQL)
    List<TemplateNameRow> findOwnedTemplateNames();

    @Query("SELECT"
            + " COALESCE((SELECT MAX(updated_at) FROM routine WHERE " + MINE_ROUTINE_SQL + "), 0) AS routineStamp,"
            + " COALESCE((SELECT COUNT(*) FROM routine WHERE " + MINE_ROUTINE_SQL + "), 0) AS routineCount,"
            + " COALESCE((SELECT COUNT(*) FROM routine_slot rs"
            + "     JOIN routine r ON r.id = rs.routine_id WHERE r." + MINE_ROUTINE_SQL + "), 0) AS slotCount,"
            + " COALESCE((SELECT COUNT(*) FROM routine_adjustment ra"
            + "     JOIN routine r ON r.id = ra.routine_id WHERE r." + MINE_ROUTINE_SQL + "), 0) AS adjustmentCount,"
            + " COALESCE((SELECT MAX(updated_at) FROM workout_session WHERE owner_user_id = "
            + CURRENT_USER_ID_SQL + "), 0) AS sessionStamp,"
            + " COALESCE((SELECT MAX(updated_at) FROM goal WHERE owner_user_id = "
            + CURRENT_USER_ID_SQL + "), 0) AS goalStamp,"
            + " COALESCE((SELECT MAX(updated_at) FROM workout_template WHERE owner_user_id = "
            + CURRENT_USER_ID_SQL + "), 0) AS templateStamp")
    LiveData<DashboardTriggerRow> observeDashboardTrigger();

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertRoutine(RoutineEntity routine);

    @Update
    void updateRoutine(RoutineEntity routine);

    @Query("UPDATE routine SET is_active = 0, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE owner_user_id = :ownerUserId AND is_active = 1 AND deleted_at IS NULL")
    void deactivateAll(String ownerUserId, long now);

    @Query("UPDATE routine SET is_active = 1, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE id = :routineId AND owner_user_id = :ownerUserId AND deleted_at IS NULL")
    int activate(String ownerUserId, String routineId, long now);

    @Query("UPDATE routine SET deleted_at = :now, is_active = 0, updated_at = :now,"
            + " sync_status = 'PENDING'"
            + " WHERE id = :routineId AND owner_user_id = :ownerUserId AND deleted_at IS NULL")
    int softDelete(String ownerUserId, String routineId, long now);

    @Query("DELETE FROM routine_slot WHERE routine_id = :routineId")
    void deleteSlots(String routineId);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertSlots(List<RoutineSlotEntity> slots);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertAdjustment(RoutineAdjustmentEntity adjustment);
}
