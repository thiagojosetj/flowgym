package io.github.thiagojosetj.gym.identity.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUserEntity, UUID> {

    Optional<AppUserEntity> findByEmailNormalizedAndDeletedAtIsNull(String emailNormalized);

    Optional<AppUserEntity> findByIdAndDeletedAtIsNull(UUID id);

    boolean existsByEmailNormalized(String emailNormalized);
}
