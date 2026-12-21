package io.github.thiagojosetj.gym.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Upsert;

import java.util.List;

import io.github.thiagojosetj.gym.data.local.entity.AchievementDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.AchievementTierEntity;
import io.github.thiagojosetj.gym.data.local.entity.UserAchievementEntity;

import static io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity.CURRENT_USER_ID_SQL;

@Dao
public interface AchievementDao {
    @Query("SELECT * FROM achievement_definition WHERE is_active = 1"
            + " AND (owner_user_id IS NULL OR owner_user_id = " + CURRENT_USER_ID_SQL + ")"
            + " ORDER BY sort_order, id")
    List<AchievementDefinitionEntity> definitions();

    @Query("SELECT t.* FROM achievement_tier t JOIN achievement_definition d ON d.id = t.definition_id"
            + " WHERE d.is_active = 1 AND (d.owner_user_id IS NULL OR d.owner_user_id = "
            + CURRENT_USER_ID_SQL + ") ORDER BY d.sort_order, t.level, t.id")
    List<AchievementTierEntity> tiers();

    @Query("SELECT * FROM user_achievement WHERE owner_user_id = " + CURRENT_USER_ID_SQL
            + " ORDER BY unlocked_at, id")
    List<UserAchievementEntity> unlocked();

    @Upsert void upsertDefinitions(List<AchievementDefinitionEntity> definitions);
    @Upsert void upsertTiers(List<AchievementTierEntity> tiers);
    @Insert(onConflict = OnConflictStrategy.IGNORE) long insertUnlock(UserAchievementEntity unlock);

    @Query("SELECT (SELECT COUNT(*) FROM achievement_definition) + (SELECT COUNT(*) FROM achievement_tier)"
            + " + (SELECT COUNT(*) FROM user_achievement) + (SELECT COUNT(*) FROM app_metadata)"
            + " + (SELECT COUNT(*) FROM workout_session)")
    LiveData<Integer> observeChanges();
}
