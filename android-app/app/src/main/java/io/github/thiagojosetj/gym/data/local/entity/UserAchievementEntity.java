package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * One unlocked achievement tier for a user (PRODUCT_SPEC §13, §18 Q5).
 *
 * <p>Rows are never revoked when sessions are deleted: {@code session_id} uses
 * {@code ON DELETE SET NULL} so historical unlocks survive even if the originating session row is
 * ever removed.
 */
@Entity(
        tableName = "user_achievement",
        foreignKeys = {
                @ForeignKey(
                        entity = AchievementDefinitionEntity.class,
                        parentColumns = "id",
                        childColumns = "definition_id",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(
                        entity = AchievementTierEntity.class,
                        parentColumns = "id",
                        childColumns = "tier_id",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(
                        entity = WorkoutSessionEntity.class,
                        parentColumns = "id",
                        childColumns = "session_id",
                        onDelete = ForeignKey.SET_NULL)
        },
        indices = {
                @Index("owner_user_id"),
                @Index("definition_id"),
                @Index("tier_id"),
                @Index("session_id"),
                @Index(value = {"owner_user_id", "tier_id"}, unique = true)
        })
public class UserAchievementEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "owner_user_id")
    public String ownerUserId = "";

    @NonNull
    @ColumnInfo(name = "definition_id")
    public String definitionId = "";

    @NonNull
    @ColumnInfo(name = "tier_id")
    public String tierId = "";

    @ColumnInfo(name = "unlocked_at")
    public long unlockedAt;

    @Nullable
    @ColumnInfo(name = "session_id")
    public String sessionId;

    @NonNull
    @ColumnInfo(name = "sync_status", defaultValue = "'PENDING'")
    public SyncStatus syncStatus = SyncStatus.PENDING;
}
