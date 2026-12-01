package io.github.thiagojosetj.gym.data.local.dao;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStateEntity;

/**
 * Persistence operations for sync cursors, conflict logs, and atomic {@code SYNCED} transitions.
 */
@Dao
public interface SyncDao {

    @Query("SELECT * FROM sync_state WHERE scope = :scope LIMIT 1")
    @Nullable
    SyncStateEntity findState(String scope);

    @Query("SELECT * FROM sync_state WHERE scope = :scope LIMIT 1")
    LiveData<SyncStateEntity> observeState(String scope);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertState(SyncStateEntity state);

    @Query("DELETE FROM sync_state WHERE scope = :scope")
    void deleteState(String scope);

    @Query("DELETE FROM sync_state")
    void deleteAllStates();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertConflict(SyncConflictEntity conflict);

    @Query("SELECT * FROM sync_conflict WHERE owner_user_id = :ownerUserId AND resolved_at IS NULL"
            + " ORDER BY created_at DESC")
    List<SyncConflictEntity> findUnresolvedConflicts(String ownerUserId);

    @Query("SELECT COUNT(*) FROM sync_conflict WHERE owner_user_id = :ownerUserId AND resolved_at IS NULL")
    LiveData<Integer> observeUnresolvedConflictCount(String ownerUserId);

    @Query("SELECT COUNT(*) FROM sync_conflict WHERE owner_user_id = :ownerUserId AND resolved_at IS NULL")
    int countUnresolvedConflicts(String ownerUserId);

    @Query("UPDATE sync_conflict SET resolved_at = :resolvedAt"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND resolved_at IS NULL")
    int markConflictResolved(String id, String ownerUserId, long resolvedAt);

    @Query("DELETE FROM sync_conflict WHERE owner_user_id = :ownerUserId")
    void deleteConflictsForUser(String ownerUserId);

    @Query("SELECT ("
            + "(SELECT COUNT(*) FROM workout_template WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM workout_session WHERE owner_user_id = :ownerUserId AND status != 'ACTIVE' AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM exercise WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM routine WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM body_measurement WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM goal WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM user_setting WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM routine_adjustment ra INNER JOIN routine r ON r.id = ra.routine_id WHERE r.owner_user_id = :ownerUserId AND ra.sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM personal_record WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM user_achievement WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + ")")
    int countPendingForUser(String ownerUserId);

    @Query("SELECT ("
            + "(SELECT COUNT(*) FROM workout_template WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM workout_session WHERE owner_user_id = :ownerUserId AND status != 'ACTIVE' AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM exercise WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM routine WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM body_measurement WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM goal WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM user_setting WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM routine_adjustment ra INNER JOIN routine r ON r.id = ra.routine_id WHERE r.owner_user_id = :ownerUserId AND ra.sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM personal_record WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + " + (SELECT COUNT(*) FROM user_achievement WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING')"
            + ")")
    LiveData<Integer> observePendingCountForUser(String ownerUserId);

    // Conditional mark-SYNCED / server_version updates (docs/SYNC.md §5.1): only transition to SYNCED
    // if updated_at did not advance locally while the push HTTP request was in flight.

    @Query("UPDATE workout_template SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    int markTemplateSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE workout_template SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    int updateTemplateServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE workout_session SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    int markSessionSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE workout_session SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    int updateSessionServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE exercise SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    int markExerciseSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE exercise SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    int updateExerciseServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE routine SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    int markRoutineSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE routine SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    int updateRoutineServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE body_measurement SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    int markBodyMeasurementSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE body_measurement SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    int updateBodyMeasurementServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE goal SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    int markGoalSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE goal SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    int updateGoalServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE user_setting SET sync_status = 'SYNCED'"
            + " WHERE owner_user_id = :ownerUserId AND setting_key = :settingKey AND updated_at = :pushedUpdatedAt")
    int markUserSettingSyncedIfUnchanged(String ownerUserId, String settingKey, long pushedUpdatedAt);

    @Query("UPDATE routine_adjustment SET sync_status = 'SYNCED' WHERE id = :id")
    int markRoutineAdjustmentSynced(String id);

    @Query("UPDATE personal_record SET sync_status = 'SYNCED' WHERE id = :id AND owner_user_id = :ownerUserId")
    int markPersonalRecordSynced(String id, String ownerUserId);

    @Query("UPDATE user_achievement SET sync_status = 'SYNCED' WHERE id = :id AND owner_user_id = :ownerUserId")
    int markUserAchievementSynced(String id, String ownerUserId);
}
