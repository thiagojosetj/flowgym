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
@Table(name = "sync_event")
@IdClass(SyncEventId.class)
public class SyncEventEntity {

    @Id
    @Column(name = "owner_user_id", nullable = false, updatable = false)
    private UUID ownerUserId;

    @Id
    @Column(name = "entity_type", nullable = false, updatable = false)
    private String entityType;

    @Id
    @Column(name = "entity_id", nullable = false, updatable = false)
    private String entityId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Column(name = "client_created_at", nullable = false, updatable = false)
    private Instant clientCreatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SyncEventEntity() {
    }

    public SyncEventEntity(
            UUID ownerUserId,
            String entityType,
            String entityId,
            String payload,
            Instant clientCreatedAt,
            Instant createdAt) {
        this.ownerUserId = ownerUserId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.payload = payload;
        this.clientCreatedAt = clientCreatedAt;
        this.createdAt = createdAt;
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

    public String getPayload() {
        return payload;
    }

    public Instant getClientCreatedAt() {
        return clientCreatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
