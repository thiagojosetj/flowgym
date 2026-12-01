package io.github.thiagojosetj.gym.sync.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sync_user_retention")
public class SyncUserRetentionEntity {

    @Id
    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(name = "min_valid_cursor", nullable = false)
    private long minValidCursor;

    @Column(name = "last_purged_at", nullable = false)
    private Instant lastPurgedAt;

    protected SyncUserRetentionEntity() {
    }

    public SyncUserRetentionEntity(UUID ownerUserId, long minValidCursor, Instant lastPurgedAt) {
        this.ownerUserId = ownerUserId;
        this.minValidCursor = minValidCursor;
        this.lastPurgedAt = lastPurgedAt;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public long getMinValidCursor() {
        return minValidCursor;
    }

    public Instant getLastPurgedAt() {
        return lastPurgedAt;
    }
}
