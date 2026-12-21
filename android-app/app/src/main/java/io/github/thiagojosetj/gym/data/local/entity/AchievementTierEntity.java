package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "achievement_tier", indices = {@Index(value = {"definition_id", "level"}, unique = true)}, foreignKeys = {@ForeignKey(entity = AchievementDefinitionEntity.class, parentColumns = "id", childColumns = "definition_id")})
public class AchievementTierEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "definition_id") @NonNull public String definitionId = "";
    @ColumnInfo(name = "level") public int level;
    @ColumnInfo(name = "name") @NonNull public String name = "";
    @ColumnInfo(name = "threshold") public long threshold;
}
