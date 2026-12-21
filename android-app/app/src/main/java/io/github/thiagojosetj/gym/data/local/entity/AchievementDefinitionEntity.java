package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "achievement_definition", indices = {@Index("owner_user_id")})
public class AchievementDefinitionEntity {
    @PrimaryKey @NonNull public String id = "";
    @ColumnInfo(name = "owner_user_id") public String ownerUserId;
    @ColumnInfo(name = "code") @NonNull public String code = "";
    @ColumnInfo(name = "category") @NonNull public String category = "";
    @ColumnInfo(name = "name") @NonNull public String name = "";
    @ColumnInfo(name = "description") @NonNull public String description = "";
    @ColumnInfo(name = "icon_key") @NonNull public String iconKey = "";
    @ColumnInfo(name = "rule_type") @NonNull public String ruleType = "";
    @ColumnInfo(name = "rule_params") @NonNull public String ruleParams = "";
    @ColumnInfo(name = "sort_order") public int sortOrder;
    @ColumnInfo(name = "is_active") public boolean isActive;
}
