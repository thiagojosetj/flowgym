package io.github.thiagojosetj.gym.data.local.dao;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseEquipmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.ExerciseMuscleEntity;
import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineAdjustmentEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineEntity;
import io.github.thiagojosetj.gym.data.local.entity.RoutineSlotEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.SessionPauseEntity;
import io.github.thiagojosetj.gym.data.local.entity.SetLogEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStateEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateExerciseGroupEntity;
import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserSettingEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutSessionEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;

/**
 * Persistence operations for sync cursors, conflict logs, aggregate serialization/hydration,
 * atomic {@code SYNCED} transitions, and account ownership transitions (docs/SYNC.md).
 */
@Dao
public abstract class SyncDao {

    // ------------------------------------------------------------------ sync_state & sync_conflict

    @Query("SELECT * FROM sync_state WHERE scope = :scope LIMIT 1")
    @Nullable
    public abstract SyncStateEntity findState(String scope);

    @Query("SELECT * FROM sync_state WHERE scope = :scope LIMIT 1")
    public abstract LiveData<SyncStateEntity> observeState(String scope);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void upsertState(SyncStateEntity state);

    @Query("DELETE FROM sync_state WHERE scope = :scope")
    public abstract void deleteState(String scope);

    @Query("DELETE FROM sync_state")
    public abstract void deleteAllStates();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertConflict(SyncConflictEntity conflict);

    @Query("SELECT * FROM sync_conflict WHERE owner_user_id = :ownerUserId AND resolved_at IS NULL"
            + " ORDER BY created_at DESC")
    public abstract List<SyncConflictEntity> findUnresolvedConflicts(String ownerUserId);

    @Query("SELECT COUNT(*) FROM sync_conflict WHERE owner_user_id = :ownerUserId AND resolved_at IS NULL")
    public abstract LiveData<Integer> observeUnresolvedConflictCount(String ownerUserId);

    @Query("SELECT COUNT(*) FROM sync_conflict WHERE owner_user_id = :ownerUserId AND resolved_at IS NULL")
    public abstract int countUnresolvedConflicts(String ownerUserId);

    @Query("UPDATE sync_conflict SET resolved_at = :resolvedAt"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND resolved_at IS NULL")
    public abstract int markConflictResolved(String id, String ownerUserId, long resolvedAt);

    @Query("DELETE FROM sync_conflict WHERE owner_user_id = :ownerUserId")
    public abstract void deleteConflictsForUser(String ownerUserId);

    // ------------------------------------------------------------------ counts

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
    public abstract int countPendingForUser(String ownerUserId);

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
    public abstract LiveData<Integer> observePendingCountForUser(String ownerUserId);

    @Query("SELECT ("
            + "(SELECT COUNT(*) FROM workout_template WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL)"
            + " + (SELECT COUNT(*) FROM workout_session WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL)"
            + " + (SELECT COUNT(*) FROM exercise WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL)"
            + " + (SELECT COUNT(*) FROM routine WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL)"
            + " + (SELECT COUNT(*) FROM body_measurement WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL)"
            + " + (SELECT COUNT(*) FROM goal WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL)"
            + ")")
    public abstract int countOwnedRecordsForUser(String ownerUserId);

    // ------------------------------------------------------------------ pending & lookup queries

    @Query("SELECT * FROM exercise WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY updated_at ASC")
    public abstract List<ExerciseEntity> findPendingExercises(String ownerUserId);

    @Query("SELECT * FROM exercise WHERE id = :id LIMIT 1")
    @Nullable
    public abstract ExerciseEntity findExerciseAny(String id);

    @Query("SELECT * FROM exercise WHERE owner_user_id = :ownerUserId")
    public abstract List<ExerciseEntity> findAllCustomExercises(String ownerUserId);

    @Query("SELECT * FROM exercise_muscle WHERE exercise_id = :exerciseId ORDER BY role, sort_order")
    public abstract List<ExerciseMuscleEntity> findExerciseMuscles(String exerciseId);

    @Query("SELECT * FROM exercise_equipment WHERE exercise_id = :exerciseId ORDER BY is_primary DESC")
    public abstract List<ExerciseEquipmentEntity> findExerciseEquipment(String exerciseId);

    @Query("SELECT * FROM workout_template WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY updated_at ASC")
    public abstract List<WorkoutTemplateEntity> findPendingTemplates(String ownerUserId);

    @Query("SELECT * FROM workout_template WHERE id = :id AND owner_user_id = :ownerUserId LIMIT 1")
    @Nullable
    public abstract WorkoutTemplateEntity findTemplateAny(String id, String ownerUserId);

    @Query("SELECT * FROM workout_template WHERE owner_user_id = :ownerUserId")
    public abstract List<WorkoutTemplateEntity> findAllTemplates(String ownerUserId);

    @Query("SELECT * FROM template_exercise_group WHERE template_id = :templateId ORDER BY position ASC")
    public abstract List<TemplateExerciseGroupEntity> findTemplateGroups(String templateId);

    @Query("SELECT * FROM template_exercise WHERE template_id = :templateId ORDER BY position ASC")
    public abstract List<TemplateExerciseEntity> findTemplateExercises(String templateId);

    @Query("SELECT ts.* FROM template_set ts INNER JOIN template_exercise te ON te.id = ts.template_exercise_id"
            + " WHERE te.template_id = :templateId ORDER BY te.position ASC, ts.position ASC")
    public abstract List<TemplateSetEntity> findTemplateSets(String templateId);

    @Query("SELECT * FROM workout_session WHERE owner_user_id = :ownerUserId AND status != 'ACTIVE' AND sync_status = 'PENDING' ORDER BY updated_at ASC")
    public abstract List<WorkoutSessionEntity> findPendingSessions(String ownerUserId);

    @Query("SELECT * FROM workout_session WHERE id = :id AND owner_user_id = :ownerUserId LIMIT 1")
    @Nullable
    public abstract WorkoutSessionEntity findSessionAny(String id, String ownerUserId);

    @Query("SELECT * FROM workout_session WHERE owner_user_id = :ownerUserId AND status != 'ACTIVE'")
    public abstract List<WorkoutSessionEntity> findAllFinishedSessions(String ownerUserId);

    @Query("SELECT * FROM session_pause WHERE session_id = :sessionId ORDER BY started_at ASC")
    public abstract List<SessionPauseEntity> findSessionPauses(String sessionId);

    @Query("SELECT * FROM session_exercise_group WHERE session_id = :sessionId ORDER BY position ASC")
    public abstract List<SessionExerciseGroupEntity> findSessionGroups(String sessionId);

    @Query("SELECT * FROM session_exercise WHERE session_id = :sessionId ORDER BY position ASC")
    public abstract List<SessionExerciseEntity> findSessionExercises(String sessionId);

    @Query("SELECT sl.* FROM set_log sl INNER JOIN session_exercise se ON se.id = sl.session_exercise_id"
            + " WHERE se.session_id = :sessionId ORDER BY se.position ASC, (sl.parent_set_id IS NOT NULL) ASC, sl.position ASC")
    public abstract List<SetLogEntity> findSessionSets(String sessionId);

    @Query("SELECT EXISTS(SELECT 1 FROM set_log WHERE id = :setLogId)")
    public abstract boolean setLogExists(String setLogId);

    @Query("SELECT EXISTS(SELECT 1 FROM workout_session WHERE id = :sessionId)")
    public abstract boolean sessionExists(String sessionId);

    @Query("SELECT EXISTS(SELECT 1 FROM exercise WHERE id = :exerciseId)")
    public abstract boolean exerciseExists(String exerciseId);

    @Query("SELECT EXISTS(SELECT 1 FROM workout_template WHERE id = :templateId)")
    public abstract boolean templateExists(String templateId);

    @Query("SELECT EXISTS(SELECT 1 FROM routine WHERE id = :routineId)")
    public abstract boolean routineExists(String routineId);

    @Query("SELECT EXISTS(SELECT 1 FROM routine_adjustment WHERE id = :adjustmentId)")
    public abstract boolean routineAdjustmentExists(String adjustmentId);

    @Query("SELECT EXISTS(SELECT 1 FROM body_measurement WHERE id = :measurementId)")
    public abstract boolean bodyMeasurementExists(String measurementId);

    @Query("SELECT EXISTS(SELECT 1 FROM goal WHERE id = :goalId)")
    public abstract boolean goalExists(String goalId);

    @Query("SELECT EXISTS(SELECT 1 FROM personal_record WHERE id = :recordId)")
    public abstract boolean personalRecordExists(String recordId);

    @Query("SELECT EXISTS(SELECT 1 FROM exercise WHERE id = :exerciseId AND (owner_user_id IS NULL OR owner_user_id = :ownerUserId))")
    public abstract boolean exerciseVisibleToUser(String exerciseId, String ownerUserId);

    @Query("SELECT EXISTS(SELECT 1 FROM workout_template WHERE id = :templateId AND owner_user_id = :ownerUserId)")
    public abstract boolean templateOwnedBy(String templateId, String ownerUserId);

    @Query("SELECT EXISTS(SELECT 1 FROM routine WHERE id = :routineId AND owner_user_id = :ownerUserId)")
    public abstract boolean routineOwnedBy(String routineId, String ownerUserId);

    @Query("SELECT EXISTS(SELECT 1 FROM workout_session WHERE id = :sessionId AND owner_user_id = :ownerUserId)")
    public abstract boolean sessionOwnedBy(String sessionId, String ownerUserId);

    @Query("SELECT EXISTS(SELECT 1 FROM routine WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL AND is_active = 1)")
    public abstract boolean hasActiveRoutine(String ownerUserId);

    @Query("SELECT EXISTS(SELECT 1 FROM goal WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL AND is_active = 1)")
    public abstract boolean hasActiveGoal(String ownerUserId);

    @Query("SELECT * FROM routine WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY updated_at ASC")
    public abstract List<RoutineEntity> findPendingRoutines(String ownerUserId);

    @Query("SELECT * FROM routine WHERE id = :id AND owner_user_id = :ownerUserId LIMIT 1")
    @Nullable
    public abstract RoutineEntity findRoutineAny(String id, String ownerUserId);

    @Query("SELECT * FROM routine WHERE owner_user_id = :ownerUserId")
    public abstract List<RoutineEntity> findAllRoutines(String ownerUserId);

    @Query("SELECT * FROM routine_slot WHERE routine_id = :routineId ORDER BY day_index ASC")
    public abstract List<RoutineSlotEntity> findRoutineSlots(String routineId);

    @Query("SELECT * FROM body_measurement WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY updated_at ASC")
    public abstract List<BodyMeasurementEntity> findPendingBodyMeasurements(String ownerUserId);

    @Query("SELECT * FROM body_measurement WHERE id = :id AND owner_user_id = :ownerUserId LIMIT 1")
    @Nullable
    public abstract BodyMeasurementEntity findBodyMeasurementAny(String id, String ownerUserId);

    @Query("SELECT * FROM body_measurement WHERE owner_user_id = :ownerUserId")
    public abstract List<BodyMeasurementEntity> findAllBodyMeasurements(String ownerUserId);

    @Query("SELECT * FROM body_metric_value WHERE measurement_id = :measurementId")
    public abstract List<BodyMetricValueEntity> findBodyMetricValues(String measurementId);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract void insertBodyMetricDefinitionIfAbsent(BodyMetricDefinitionEntity definition);

    @Query("SELECT EXISTS(SELECT 1 FROM body_metric_definition WHERE id = :metricId)")
    public abstract boolean bodyMetricDefinitionExists(String metricId);

    @Query("SELECT * FROM goal WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY updated_at ASC")
    public abstract List<GoalEntity> findPendingGoals(String ownerUserId);

    @Query("SELECT * FROM goal WHERE id = :id AND owner_user_id = :ownerUserId LIMIT 1")
    @Nullable
    public abstract GoalEntity findGoalAny(String id, String ownerUserId);

    @Query("SELECT * FROM goal WHERE owner_user_id = :ownerUserId")
    public abstract List<GoalEntity> findAllGoals(String ownerUserId);

    @Query("SELECT * FROM user_setting WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY updated_at ASC")
    public abstract List<UserSettingEntity> findPendingUserSettings(String ownerUserId);

    @Query("SELECT * FROM user_setting WHERE owner_user_id = :ownerUserId AND setting_key = :key LIMIT 1")
    @Nullable
    public abstract UserSettingEntity findUserSetting(String ownerUserId, String key);

    @Query("SELECT * FROM user_setting WHERE owner_user_id = :ownerUserId")
    public abstract List<UserSettingEntity> findAllUserSettings(String ownerUserId);

    @Query("SELECT ra.* FROM routine_adjustment ra INNER JOIN routine r ON r.id = ra.routine_id"
            + " WHERE r.owner_user_id = :ownerUserId AND ra.sync_status = 'PENDING' ORDER BY ra.created_at ASC")
    public abstract List<RoutineAdjustmentEntity> findPendingRoutineAdjustments(String ownerUserId);

    @Query("SELECT * FROM routine_adjustment WHERE id = :id LIMIT 1")
    @Nullable
    public abstract RoutineAdjustmentEntity findRoutineAdjustmentById(String id);

    @Query("SELECT * FROM personal_record WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY achieved_at ASC")
    public abstract List<PersonalRecordEntity> findPendingPersonalRecords(String ownerUserId);

    @Query("SELECT * FROM personal_record WHERE id = :id LIMIT 1")
    @Nullable
    public abstract PersonalRecordEntity findPersonalRecordById(String id);

    @Query("SELECT * FROM user_achievement WHERE owner_user_id = :ownerUserId AND sync_status = 'PENDING' ORDER BY unlocked_at ASC")
    public abstract List<UserAchievementEntity> findPendingUserAchievements(String ownerUserId);

    @Query("SELECT * FROM user_achievement WHERE id = :id LIMIT 1")
    @Nullable
    public abstract UserAchievementEntity findUserAchievementById(String id);

    @Query("SELECT ra.* FROM routine_adjustment ra INNER JOIN routine r ON r.id = ra.routine_id"
            + " WHERE r.owner_user_id = :ownerUserId AND r.deleted_at IS NULL"
            + " ORDER BY ra.effective_date ASC, ra.created_at ASC, ra.id ASC")
    public abstract List<RoutineAdjustmentEntity> findAllRoutineAdjustments(String ownerUserId);

    @Query("SELECT * FROM personal_record WHERE owner_user_id = :ownerUserId"
            + " ORDER BY achieved_at ASC, id ASC")
    public abstract List<PersonalRecordEntity> findAllPersonalRecords(String ownerUserId);

    @Query("SELECT * FROM user_achievement WHERE owner_user_id = :ownerUserId"
            + " ORDER BY unlocked_at ASC, id ASC")
    public abstract List<UserAchievementEntity> findAllUserAchievements(String ownerUserId);

    // ------------------------------------------------------------------ mutations for pull hydration

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertExercise(ExerciseEntity exercise);

    @Update
    public abstract void updateExercise(ExerciseEntity exercise);

    @Query("DELETE FROM exercise_muscle WHERE exercise_id = :exerciseId")
    public abstract void deleteExerciseMuscles(String exerciseId);

    @Query("DELETE FROM exercise_equipment WHERE exercise_id = :exerciseId")
    public abstract void deleteExerciseEquipment(String exerciseId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertExerciseMuscles(List<ExerciseMuscleEntity> muscles);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertExerciseEquipment(List<ExerciseEquipmentEntity> equipment);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertTemplate(WorkoutTemplateEntity template);

    @Update
    public abstract void updateTemplate(WorkoutTemplateEntity template);

    @Query("DELETE FROM template_exercise WHERE template_id = :templateId")
    public abstract void deleteTemplateExercises(String templateId);

    @Query("DELETE FROM template_exercise_group WHERE template_id = :templateId")
    public abstract void deleteTemplateGroups(String templateId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertTemplateGroups(List<TemplateExerciseGroupEntity> groups);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertTemplateExercises(List<TemplateExerciseEntity> exercises);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertTemplateSets(List<TemplateSetEntity> sets);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertSession(WorkoutSessionEntity session);

    @Update
    public abstract void updateSession(WorkoutSessionEntity session);

    @Query("DELETE FROM session_pause WHERE session_id = :sessionId")
    public abstract void deleteSessionPauses(String sessionId);

    @Query("DELETE FROM session_exercise WHERE session_id = :sessionId")
    public abstract void deleteSessionExercises(String sessionId);

    @Query("DELETE FROM session_exercise_group WHERE session_id = :sessionId")
    public abstract void deleteSessionGroups(String sessionId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertSessionPauses(List<SessionPauseEntity> pauses);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertSessionGroups(List<SessionExerciseGroupEntity> groups);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertSessionExercises(List<SessionExerciseEntity> exercises);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertSetLogs(List<SetLogEntity> sets);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertRoutine(RoutineEntity routine);

    @Update
    public abstract void updateRoutine(RoutineEntity routine);

    @Query("DELETE FROM routine_slot WHERE routine_id = :routineId")
    public abstract void deleteRoutineSlots(String routineId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertRoutineSlots(List<RoutineSlotEntity> slots);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertBodyMeasurement(BodyMeasurementEntity measurement);

    @Update
    public abstract void updateBodyMeasurement(BodyMeasurementEntity measurement);

    @Query("DELETE FROM body_metric_value WHERE measurement_id = :measurementId")
    public abstract void deleteBodyMetricValues(String measurementId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void insertBodyMetricValues(List<BodyMetricValueEntity> values);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    public abstract void insertGoal(GoalEntity goal);

    @Update
    public abstract void updateGoal(GoalEntity goal);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract void upsertUserSetting(UserSettingEntity setting);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract void insertRoutineAdjustmentIfAbsent(RoutineAdjustmentEntity adjustment);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract void insertPersonalRecordIfAbsent(PersonalRecordEntity record);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract void insertUserAchievementIfAbsent(UserAchievementEntity achievement);

    // Full-resync hard purge helpers for synced records absent from server snapshot (after 90d purge)
    @Query("DELETE FROM workout_template WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract void hardDeleteTemplate(String id, String ownerUserId);

    @Query("DELETE FROM workout_session WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract void hardDeleteSession(String id, String ownerUserId);

    @Query("DELETE FROM routine WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract void hardDeleteRoutine(String id, String ownerUserId);

    @Query("DELETE FROM body_measurement WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract void hardDeleteBodyMeasurement(String id, String ownerUserId);

    @Query("DELETE FROM goal WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract void hardDeleteGoal(String id, String ownerUserId);

    @Query("DELETE FROM user_setting WHERE owner_user_id = :ownerUserId AND setting_key = :key")
    public abstract void hardDeleteUserSetting(String ownerUserId, String key);

    @Query("DELETE FROM exercise WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract void hardDeleteCustomExercise(String id, String ownerUserId);

    // ------------------------------------------------------------------ conditional mark SYNCED (§5.1)

    @Query("UPDATE workout_template SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    public abstract int markTemplateSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE workout_template SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    public abstract int updateTemplateServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE workout_session SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    public abstract int markSessionSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE workout_session SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    public abstract int updateSessionServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE exercise SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    public abstract int markExerciseSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE exercise SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    public abstract int updateExerciseServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE routine SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    public abstract int markRoutineSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE routine SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    public abstract int updateRoutineServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE body_measurement SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    public abstract int markBodyMeasurementSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE body_measurement SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    public abstract int updateBodyMeasurementServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE goal SET sync_status = 'SYNCED', server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at = :pushedUpdatedAt")
    public abstract int markGoalSyncedIfUnchanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE goal SET server_version = :serverVersion"
            + " WHERE id = :id AND owner_user_id = :ownerUserId AND updated_at != :pushedUpdatedAt")
    public abstract int updateGoalServerVersionIfChanged(String id, String ownerUserId, long pushedUpdatedAt, long serverVersion);

    @Query("UPDATE user_setting SET sync_status = 'SYNCED'"
            + " WHERE owner_user_id = :ownerUserId AND setting_key = :settingKey AND updated_at = :pushedUpdatedAt")
    public abstract int markUserSettingSyncedIfUnchanged(String ownerUserId, String settingKey, long pushedUpdatedAt);

    @Query("UPDATE routine_adjustment SET sync_status = 'SYNCED' WHERE id = :id")
    public abstract int markRoutineAdjustmentSynced(String id);

    @Query("UPDATE personal_record SET sync_status = 'SYNCED' WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract int markPersonalRecordSynced(String id, String ownerUserId);

    @Query("UPDATE user_achievement SET sync_status = 'SYNCED' WHERE id = :id AND owner_user_id = :ownerUserId")
    public abstract int markUserAchievementSynced(String id, String ownerUserId);

    // ------------------------------------------------------------------ account ownership & logout cleanup (§7)

    @Query("UPDATE workout_template SET owner_user_id = :toUserId, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignTemplates(String fromUserId, String toUserId);

    @Query("UPDATE workout_session SET owner_user_id = :toUserId, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignSessions(String fromUserId, String toUserId);

    @Query("UPDATE exercise SET owner_user_id = :toUserId, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignExercises(String fromUserId, String toUserId);

    @Query("UPDATE routine SET owner_user_id = :toUserId, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignRoutines(String fromUserId, String toUserId);

    @Query("UPDATE routine SET owner_user_id = :toUserId, is_active = 0, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignRoutinesInactive(String fromUserId, String toUserId);

    @Query("UPDATE routine_adjustment SET sync_status = 'PENDING' WHERE routine_id IN (SELECT id FROM routine WHERE owner_user_id = :ownerUserId)")
    public abstract void markAdjustmentsPendingForUser(String ownerUserId);

    @Query("UPDATE body_measurement SET owner_user_id = :toUserId, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignBodyMeasurements(String fromUserId, String toUserId);

    @Query("UPDATE goal SET owner_user_id = :toUserId, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignGoals(String fromUserId, String toUserId);

    @Query("UPDATE goal SET owner_user_id = :toUserId, is_active = 0, sync_status = 'PENDING', server_version = NULL WHERE owner_user_id = :fromUserId")
    public abstract void reassignGoalsInactive(String fromUserId, String toUserId);

    @Query("UPDATE OR IGNORE user_setting SET owner_user_id = :toUserId, sync_status = 'PENDING' WHERE owner_user_id = :fromUserId")
    public abstract void reassignUserSettings(String fromUserId, String toUserId);

    @Query("DELETE FROM user_setting WHERE owner_user_id = :fromUserId")
    public abstract void deleteUserSettingsForUser(String fromUserId);

    @Query("UPDATE personal_record SET owner_user_id = :toUserId, sync_status = 'PENDING' WHERE owner_user_id = :fromUserId")
    public abstract void reassignPersonalRecords(String fromUserId, String toUserId);

    @Query("UPDATE OR IGNORE user_achievement SET owner_user_id = :toUserId, sync_status = 'PENDING' WHERE owner_user_id = :fromUserId")
    public abstract void reassignUserAchievements(String fromUserId, String toUserId);

    @Query("DELETE FROM user_achievement WHERE owner_user_id = :fromUserId")
    public abstract void deleteUserAchievementsForUser(String fromUserId);

    @Query("UPDATE sync_conflict SET owner_user_id = :toUserId WHERE owner_user_id = :fromUserId")
    public abstract void reassignConflicts(String fromUserId, String toUserId);

    @Query("DELETE FROM user_profile WHERE id = :userId")
    public abstract void deleteUserProfile(String userId);

    @Query("DELETE FROM personal_record WHERE owner_user_id = :userId")
    public abstract void deletePersonalRecordsForUser(String userId);

    @Query("DELETE FROM workout_session WHERE owner_user_id = :userId")
    public abstract void deleteSessionsForUser(String userId);

    @Query("DELETE FROM workout_template WHERE owner_user_id = :userId")
    public abstract void deleteTemplatesForUser(String userId);

    @Query("DELETE FROM routine WHERE owner_user_id = :userId")
    public abstract void deleteRoutinesForUser(String userId);

    @Query("DELETE FROM body_measurement WHERE owner_user_id = :userId")
    public abstract void deleteBodyMeasurementsForUser(String userId);

    @Query("DELETE FROM goal WHERE owner_user_id = :userId")
    public abstract void deleteGoalsForUser(String userId);

    @Query("DELETE FROM exercise WHERE owner_user_id = :userId")
    public abstract void deleteExercisesForUser(String userId);

    @Transaction
    public void reassignAllData(String fromUserId, String toUserId) {
        reassignTemplates(fromUserId, toUserId);
        reassignSessions(fromUserId, toUserId);
        reassignExercises(fromUserId, toUserId);
        if (hasActiveRoutine(toUserId)) {
            reassignRoutinesInactive(fromUserId, toUserId);
        } else {
            reassignRoutines(fromUserId, toUserId);
        }
        markAdjustmentsPendingForUser(toUserId);
        reassignBodyMeasurements(fromUserId, toUserId);
        if (hasActiveGoal(toUserId)) {
            reassignGoalsInactive(fromUserId, toUserId);
        } else {
            reassignGoals(fromUserId, toUserId);
        }
        reassignUserSettings(fromUserId, toUserId);
        deleteUserSettingsForUser(fromUserId);
        reassignPersonalRecords(fromUserId, toUserId);
        reassignUserAchievements(fromUserId, toUserId);
        deleteUserAchievementsForUser(fromUserId);
        reassignConflicts(fromUserId, toUserId);
        deleteState("user:" + fromUserId);
    }

    @Transaction
    public void wipeUserData(String userId) {
        deletePersonalRecordsForUser(userId);
        deleteUserAchievementsForUser(userId);
        deleteSessionsForUser(userId);
        deleteTemplatesForUser(userId);
        deleteRoutinesForUser(userId);
        deleteBodyMeasurementsForUser(userId);
        deleteGoalsForUser(userId);
        deleteUserSettingsForUser(userId);
        deleteExercisesForUser(userId);
        deleteConflictsForUser(userId);
        deleteState("user:" + userId);
        deleteUserProfile(userId);
    }
}
