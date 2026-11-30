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

import io.github.thiagojosetj.gym.data.local.entity.GoalEntity;
import io.github.thiagojosetj.gym.domain.routine.GoalKind;

/**
 * Persistence for training goals (ROU-05, DATABASE.md §2e).
 */
@Dao
public interface GoalDao {

    String MINE_GOAL_SQL = "owner_user_id = " + CURRENT_USER_ID_SQL + " AND deleted_at IS NULL";

    @Nullable
    @Query("SELECT * FROM goal WHERE " + MINE_GOAL_SQL
            + " AND kind = :kind AND is_active = 1 ORDER BY updated_at DESC LIMIT 1")
    GoalEntity findActiveByKind(GoalKind kind);

    @Query("SELECT * FROM goal WHERE " + MINE_GOAL_SQL
            + " AND kind = :kind AND is_active = 1 ORDER BY updated_at DESC LIMIT 1")
    LiveData<GoalEntity> observeActiveByKind(GoalKind kind);

    @Query("SELECT * FROM goal WHERE " + MINE_GOAL_SQL
            + " ORDER BY is_active DESC, updated_at DESC")
    List<GoalEntity> findAll();

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(GoalEntity goal);

    @Update
    void update(GoalEntity goal);

    @Query("UPDATE goal SET is_active = 0, updated_at = :now, sync_status = 'PENDING'"
            + " WHERE owner_user_id = :ownerUserId AND kind = :kind AND is_active = 1"
            + " AND deleted_at IS NULL")
    void deactivateActiveByKind(String ownerUserId, GoalKind kind, long now);

    @Query("UPDATE goal SET deleted_at = :now, is_active = 0, updated_at = :now,"
            + " sync_status = 'PENDING'"
            + " WHERE id = :goalId AND owner_user_id = :ownerUserId AND deleted_at IS NULL")
    int softDelete(String ownerUserId, String goalId, long now);
}
