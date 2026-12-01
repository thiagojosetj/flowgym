package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import io.github.thiagojosetj.gym.domain.achievement.AchievementCategory;
import io.github.thiagojosetj.gym.domain.achievement.AchievementRuleType;

/**
 * Data-driven achievement definition (PRODUCT_SPEC §13, docs/DATABASE.md §2f).
 *
 * <p>{@code owner_user_id == null} denotes bundled catalog definitions.
 */
@Entity(
        tableName = "achievement_definition",
        indices = {
                @Index(value = "code", unique = true),
                @Index("owner_user_id")
        })
public class AchievementDefinitionEntity {

    @PrimaryKey
    @NonNull
    public String id = "";

    @Nullable
    @ColumnInfo(name = "owner_user_id")
    public String ownerUserId;

    @NonNull
    public String code = "";

    @NonNull
    public AchievementCategory category = AchievementCategory.EXPERIENCE;

    @NonNull
    public String name = "";

    @NonNull
    public String description = "";

    @NonNull
    @ColumnInfo(name = "icon_key")
    public String iconKey = "";

    @NonNull
    @ColumnInfo(name = "rule_type")
    public AchievementRuleType ruleType = AchievementRuleType.TOTAL_SESSIONS;

    @Nullable
    @ColumnInfo(name = "exercise_id")
    public String exerciseId;

    @ColumnInfo(name = "sort_order")
    public int sortOrder;

    @ColumnInfo(name = "is_active")
    public boolean isActive = true;
}
