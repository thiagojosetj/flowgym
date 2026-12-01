package io.github.thiagojosetj.gym.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Pull cursor and sync watermark per scope (docs/SYNC.md §4).
 */
@Entity(tableName = "sync_state")
public class SyncStateEntity {

    @PrimaryKey
    @NonNull
    public String scope = "";

    public long cursor;

    @Nullable
    @ColumnInfo(name = "last_success_at")
    public Long lastSuccessAt;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;
}
