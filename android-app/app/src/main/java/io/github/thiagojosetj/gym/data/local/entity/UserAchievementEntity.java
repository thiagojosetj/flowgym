package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "user_achievement", indices = {@Index("definition_id"), @Index("tier_id"), @Index(value = {"owner_user_id", "tier_id"}, unique = true)}, foreignKeys = {@ForeignKey(entity = AchievementDefinitionEntity.class, parentColumns = "id", childColumns = "definition_id"), @ForeignKey(entity = AchievementTierEntity.class, parentColumns = "id", childColumns = "tier_id")})
public class UserAchievementEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "owner_user_id") @NonNull public String ownerUserId = "";
    @ColumnInfo(name = "definition_id") @NonNull public String definitionId = "";
    @ColumnInfo(name = "tier_id") @NonNull public String tierId = "";
    @ColumnInfo(name = "unlocked_at") public long unlockedAt;
    @ColumnInfo(name = "session_id") public String sessionId;
    @ColumnInfo(name = "session_date") public String sessionDate;
}
