package io.github.thiagojosetj.gym.identity.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUserEntity, UUID> {

    Optional<AppUserEntity> findByEmailNormalizedAndDeletedAtIsNull(String emailNormalized);

    Optional<AppUserEntity> findByIdAndDeletedAtIsNull(UUID id);

    boolean existsByEmailNormalized(String emailNormalized);

    /**
     * Serializes concurrent per-user writers without blocking {@code FOR KEY SHARE} checks held by
     * {@code REQUIRES_NEW} child inserts referencing {@code app_user(id)}.
     */
    @Query(value = "SELECT id FROM app_user WHERE id = :userId FOR NO KEY UPDATE", nativeQuery = true)
    Optional<UUID> lockUserRowForUpdate(@Param("userId") UUID userId);
}
