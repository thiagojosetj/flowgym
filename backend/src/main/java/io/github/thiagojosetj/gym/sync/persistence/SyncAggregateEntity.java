package io.github.thiagojosetj.gym.sync.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sync_aggregate")
@IdClass(SyncAggregateId.class)
public class SyncAggregateEntity {

    @Id
    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Id
    @Column(name = "entity_type", nullable = false, updatable = false)
    private String entityType;

    @Id
    @Column(name = "entity_id", nullable = false, updatable = false)
    private String entityId;

    @Column(name = "server_version", nullable = false)
    private long serverVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Column(name = "client_updated_at", nullable = false)
    private Instant clientUpdatedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected SyncAggregateEntity() {
    }

    public SyncAggregateEntity(
            UUID ownerUserId,
            String entityType,
            String entityId,
            long serverVersion,
            String payload,
            Instant clientUpdatedAt,
            Instant updatedAt,
            Instant deletedAt) {
        this.ownerUserId = ownerUserId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.serverVersion = serverVersion;
        this.payload = payload;
        this.clientUpdatedAt = clientUpdatedAt;
        this.updatedAt = updatedAt;
        this.deletedAt = deletedAt;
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

    public String getPayload() {
        return payload;
    }

    public Instant getClientUpdatedAt() {
        return clientUpdatedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void update(String payload, Instant clientUpdatedAt, Instant serverUpdatedAt, boolean deleted) {
        this.serverVersion = this.serverVersion + 1;
        this.payload = payload;
        this.clientUpdatedAt = clientUpdatedAt;
        this.updatedAt = serverUpdatedAt;
        this.deletedAt = deleted ? serverUpdatedAt : null;
    }
}
