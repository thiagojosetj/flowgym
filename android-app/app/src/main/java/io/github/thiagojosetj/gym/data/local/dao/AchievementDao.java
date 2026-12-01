package io.github.thiagojosetj.gym.data.local.dao;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;
import io.github.thiagojosetj.gym.data.local.row.AchievementTriggerRow;

/**
 * Persistence for data-driven achievement definitions, progressive tiers, and permanent user
 * unlocks (PRODUCT_SPEC §13, §18 Q5).
 */
@Dao
public interface AchievementDao {

    @Query("SELECT * FROM achievement_definition WHERE is_active = 1 ORDER BY sort_order ASC, code ASC")
    List<AchievementDefinitionEntity> findActiveDefinitions();

    @Query("SELECT * FROM achievement_tier ORDER BY definition_id ASC, level ASC")
    List<AchievementTierEntity> findAllTiers();

    @Query("SELECT * FROM user_achievement WHERE owner_user_id = :ownerUserId"
            + " ORDER BY unlocked_at ASC, id ASC")
    List<UserAchievementEntity> findUnlockedForUser(String ownerUserId);

    @Query("SELECT * FROM user_achievement"
            + " WHERE owner_user_id = :ownerUserId AND session_id = :sessionId"
            + " ORDER BY unlocked_at ASC, id ASC")
    List<UserAchievementEntity> findUnlockedBySession(String ownerUserId, String sessionId);

    @Query("SELECT"
            + " COALESCE((SELECT COUNT(*) FROM user_achievement WHERE owner_user_id = "
            + CURRENT_USER_ID_SQL + "), 0) AS unlockedCount,"
            + " COALESCE((SELECT MAX(unlocked_at) FROM user_achievement WHERE owner_user_id = "
            + CURRENT_USER_ID_SQL + "), 0) AS unlockedStamp,"
            + " COALESCE((SELECT MAX(updated_at) FROM workout_session WHERE owner_user_id = "
            + CURRENT_USER_ID_SQL + "), 0) AS sessionStamp,"
            + " COALESCE((SELECT MAX(updated_at) FROM routine WHERE owner_user_id = "
            + CURRENT_USER_ID_SQL + "), 0) AS routineStamp")
    LiveData<AchievementTriggerRow> observeTrigger();

    @Query("SELECT id FROM workout_session WHERE owner_user_id = :ownerUserId"
            + " AND deleted_at IS NULL AND status = 'COMPLETED'"
            + " ORDER BY local_date ASC, started_at ASC, id ASC")
    List<String> findCompletedSessionIds(String ownerUserId);

    @Query("SELECT COUNT(*) FROM personal_record pr"
            + " JOIN workout_session s ON s.id = pr.session_id"
            + " WHERE pr.owner_user_id = :ownerUserId"
            + " AND s.owner_user_id = :ownerUserId"
            + " AND s.deleted_at IS NULL AND s.status = 'COMPLETED'"
            + " AND pr.is_baseline = 0")
    int countNonBaselinePersonalRecords(String ownerUserId);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertDefinitions(List<AchievementDefinitionEntity> definitions);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertTiers(List<AchievementTierEntity> tiers);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertUnlocked(List<UserAchievementEntity> unlocked);
}
