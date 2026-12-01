package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Progressive tier belonging to an {@link AchievementDefinitionEntity} (Bronze through Platina).
 */
@Entity(
        tableName = "achievement_tier",
        foreignKeys = {
                @ForeignKey(
                        entity = AchievementDefinitionEntity.class,
                        parentColumns = "id",
                        childColumns = "definition_id",
                        onDelete = ForeignKey.CASCADE)
        },
        indices = {
                @Index("definition_id"),
                @Index(value = {"definition_id", "level"}, unique = true)
        })
public class AchievementTierEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @NonNull
    @ColumnInfo(name = "definition_id")
    public String definitionId = "";

    public int level;

    @NonNull
    public String name = "";

    public long threshold;
}
