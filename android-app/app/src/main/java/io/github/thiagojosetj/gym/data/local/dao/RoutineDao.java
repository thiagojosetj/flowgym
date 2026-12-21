package io.github.thiagojosetj.gym.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;
import io.github.thiagojosetj.gym.data.local.entity.*;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

@Dao
public interface RoutineDao {
    @Query("SELECT (SELECT COUNT(*) FROM routine) + (SELECT COUNT(*) FROM routine_slot)"
            + " + (SELECT COUNT(*) FROM routine_adjustment) + (SELECT COUNT(*) FROM workout_session)"
            + " + (SELECT COUNT(*) FROM goal) + (SELECT COUNT(*) FROM workout_template)"
            + " + (SELECT COUNT(*) FROM app_metadata)")
    LiveData<Integer> observeChanges();

    @Query("SELECT * FROM routine WHERE owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND is_active = 1 AND deleted_at IS NULL LIMIT 1")
    RoutineEntity active();

    @Query("SELECT * FROM routine_slot WHERE routine_id = :id ORDER BY day_index")
    List<RoutineSlotEntity> slots(String id);

    @Query("SELECT * FROM routine_adjustment WHERE routine_id = :id ORDER BY effective_date, created_at, id")
    List<RoutineAdjustmentEntity> adjustments(String id);

    @Query("SELECT * FROM goal WHERE owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND kind = 'SESSIONS_PER_WEEK' AND is_active = 1 AND deleted_at IS NULL LIMIT 1")
    GoalEntity goal();

    @Query("SELECT * FROM workout_session WHERE owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND status = 'COMPLETED' AND deleted_at IS NULL ORDER BY started_at, id")
    List<WorkoutSessionEntity> sessions();

    @Query("SELECT * FROM workout_template WHERE owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND deleted_at IS NULL ORDER BY name, id")
    List<WorkoutTemplateEntity> templates();

    @Insert void insertRoutine(RoutineEntity routine);
    @Insert void insertSlots(List<RoutineSlotEntity> slots);
    @Insert void insertAdjustment(RoutineAdjustmentEntity adjustment);
    @Insert void insertGoal(GoalEntity goal);

    @Query("UPDATE routine SET reminder_enabled = :enabled, reminder_time = :time,"
            + " reminder_lead_minutes = :lead, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE id = :id AND owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND is_active = 1 AND deleted_at IS NULL")
    void configureReminder(String id, boolean enabled, String time, int lead, long now);

    @Query("UPDATE routine SET is_active = 0, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE owner_user_id = " + CURRENT_USER_ID_SQL + " AND is_active = 1")
    void archiveRoutines(long now);

    @Query("UPDATE goal SET is_active = 0, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE owner_user_id = " + CURRENT_USER_ID_SQL + " AND is_active = 1")
    void archiveGoals(long now);
}
