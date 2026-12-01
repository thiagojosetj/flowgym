package io.github.thiagojosetj.gym.sync.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SyncUserRetentionRepository extends JpaRepository<SyncUserRetentionEntity, UUID> {
}
