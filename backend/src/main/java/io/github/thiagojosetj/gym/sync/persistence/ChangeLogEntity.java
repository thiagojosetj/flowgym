package io.github.thiagojosetj.gym.sync.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "change_log")
public class ChangeLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "seq", nullable = false, updatable = false)
    private Long seq;

    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Column(name = "entity_type", nullable = false, updatable = false)
    private String entityType;

    @Column(name = "entity_id", nullable = false, updatable = false)
    private String entityId;

    @Column(name = "server_version", nullable = false, updatable = false)
    private long serverVersion;

    @Column(name = "deleted", nullable = false, updatable = false)
    private boolean deleted;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ChangeLogEntity() {
    }

    public ChangeLogEntity(
            UUID ownerUserId,
            String entityType,
            String entityId,
            long serverVersion,
            boolean deleted,
            Instant createdAt) {
        this.ownerUserId = ownerUserId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.serverVersion = serverVersion;
        this.deleted = deleted;
        this.createdAt = createdAt;
    }

    public Long getSeq() {
        return seq;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public long getServerVersion() {
        return serverVersion;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
