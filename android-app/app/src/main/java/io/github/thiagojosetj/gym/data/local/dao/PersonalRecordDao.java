package io.github.thiagojosetj.gym.data.local.dao;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.PersonalRecordEntity;
import io.github.thiagojosetj.gym.data.local.row.PersonalRecordRow;

/**
 * Persisted personal-record milestones (PRODUCT_SPEC §10).
 *
 * <p>Every read filters by {@code owner_user_id} and excludes deleted/non-completed sessions.
 */
@Dao
public interface PersonalRecordDao {

    String MINE_PR_SQL = "pr.owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND s.owner_user_id = " + CURRENT_USER_ID_SQL
            + " AND s.deleted_at IS NULL AND s.status = 'COMPLETED'";

    String PR_SELECT = "SELECT pr.id AS id, pr.exercise_id AS exerciseId,"
            + " COALESCE((SELECT se.exercise_name FROM session_exercise se"
            + "     WHERE se.session_id = pr.session_id AND se.exercise_id = pr.exercise_id"
            + "     ORDER BY se.position LIMIT 1), '') AS exerciseName,"
            + " pr.record_type AS recordType, pr.value AS value, pr.weight_g AS weightGrams,"
            + " pr.reps AS reps, pr.load_basis AS loadBasis, pr.session_id AS sessionId,"
            + " pr.set_log_id AS setLogId, s.local_date AS localDate,"
            + " pr.achieved_at AS achievedAt, pr.is_baseline AS isBaseline"
            + " FROM personal_record pr"
            + " JOIN workout_session s ON s.id = pr.session_id WHERE ";

    String TYPE_ORDER_SQL = "CASE pr.record_type"
            + " WHEN 'MAX_WEIGHT' THEN 0"
            + " WHEN 'MAX_SET_VOLUME' THEN 1"
            + " WHEN 'MAX_SESSION_VOLUME' THEN 2"
            + " WHEN 'MAX_REPS_AT_WEIGHT' THEN 3"
            + " ELSE 4 END";

    @Query(PR_SELECT + "pr.exercise_id = :exerciseId AND " + MINE_PR_SQL
            + " ORDER BY s.started_at ASC, pr.achieved_at ASC, " + TYPE_ORDER_SQL
            + ", pr.weight_g DESC, pr.id ASC")
    List<PersonalRecordRow> findByExercise(String exerciseId);

    @Query(PR_SELECT + "pr.session_id = :sessionId AND pr.is_baseline = 0 AND " + MINE_PR_SQL
            + " ORDER BY COALESCE((SELECT MIN(se.position) FROM session_exercise se"
            + "     WHERE se.session_id = pr.session_id AND se.exercise_id = pr.exercise_id), 0),"
            + " pr.achieved_at ASC, " + TYPE_ORDER_SQL + ", pr.weight_g DESC, pr.id ASC")
    List<PersonalRecordRow> findAchievedBySession(String sessionId);

    @Query(PR_SELECT + "pr.session_id = :sessionId AND " + MINE_PR_SQL
            + " ORDER BY pr.achieved_at ASC, " + TYPE_ORDER_SQL + ", pr.weight_g DESC, pr.id ASC")
    List<PersonalRecordRow> findAllBySession(String sessionId);

    @Query("SELECT COUNT(*) FROM personal_record pr"
            + " JOIN workout_session s ON s.id = pr.session_id"
            + " WHERE pr.owner_user_id = :ownerUserId"
            + " AND pr.exercise_id = :exerciseId"
            + " AND s.owner_user_id = :ownerUserId"
            + " AND s.deleted_at IS NULL AND s.status = 'COMPLETED'")
    int countByExercise(String ownerUserId, String exerciseId);

    @Query("SELECT COUNT(*) FROM personal_record WHERE owner_user_id = :ownerUserId"
            + " AND session_id = :sessionId AND exercise_id = :exerciseId")
    int countBySessionAndExercise(String ownerUserId, String sessionId, String exerciseId);

    @Query("SELECT DISTINCT exercise_id FROM session_exercise WHERE session_id = :sessionId")
    List<String> findDistinctExerciseIdsInSession(String sessionId);

    @Query("SELECT DISTINCT se.exercise_id FROM session_exercise se"
            + " JOIN workout_session s ON s.id = se.session_id"
            + " WHERE s.owner_user_id = :ownerUserId AND s.deleted_at IS NULL"
            + " AND s.status = 'COMPLETED'")
    List<String> findAllCompletedExerciseIds(String ownerUserId);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertAll(List<PersonalRecordEntity> records);

    @Query("DELETE FROM personal_record WHERE owner_user_id = :ownerUserId"
            + " AND exercise_id = :exerciseId")
    void deleteByExercise(String ownerUserId, String exerciseId);

    @Query("DELETE FROM personal_record WHERE owner_user_id = :ownerUserId")
    void deleteAllForUser(String ownerUserId);
}
