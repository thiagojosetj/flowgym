package io.github.thiagojosetj.gym.sync.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SyncAggregateRepository extends JpaRepository<SyncAggregateEntity, SyncAggregateId> {

    List<SyncAggregateEntity> findByOwnerUserIdAndDeletedAtIsNullOrderByUpdatedAtAsc(UUID ownerUserId);
}
