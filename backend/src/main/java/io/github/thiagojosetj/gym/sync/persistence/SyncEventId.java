package io.github.thiagojosetj.gym.sync.persistence;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class SyncEventId implements Serializable {

    private UUID ownerUserId;
    private String entityType;
    private String entityId;

    public SyncEventId() {
    }

    public SyncEventId(UUID ownerUserId, String entityType, String entityId) {
        this.ownerUserId = ownerUserId;
        this.entityType = entityType;
        this.entityId = entityId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SyncEventId other)) {
            return false;
        }
        return Objects.equals(ownerUserId, other.ownerUserId)
                && Objects.equals(entityType, other.entityType)
                && Objects.equals(entityId, other.entityId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ownerUserId, entityType, entityId);
    }
}
