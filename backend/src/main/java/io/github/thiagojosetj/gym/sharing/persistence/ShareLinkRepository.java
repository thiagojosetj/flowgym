package io.github.thiagojosetj.gym.sharing.persistence;

import io.github.thiagojosetj.gym.sharing.domain.ShareKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShareLinkRepository extends JpaRepository<ShareLinkEntity, UUID> {

    Optional<ShareLinkEntity> findByShareCode(String shareCode);

    Optional<ShareLinkEntity> findByShareToken(String shareToken);

    Optional<ShareLinkEntity> findByIdAndOwnerUserId(UUID id, UUID ownerUserId);

    List<ShareLinkEntity> findByOwnerUserIdOrderByCreatedAtDesc(UUID ownerUserId);

    List<ShareLinkEntity> findByOwnerUserIdAndKindAndSourceIdOrderByCreatedAtDesc(
            UUID ownerUserId, ShareKind kind, String sourceId);

    boolean existsByShareCode(String shareCode);

    @Query("SELECT COUNT(s) FROM ShareLinkEntity s WHERE s.ownerUserId = :ownerUserId "
            + "AND s.revokedAt IS NULL AND (s.expiresAt IS NULL OR s.expiresAt > :now)")
    long countActiveByOwnerUserId(@Param("ownerUserId") UUID ownerUserId, @Param("now") Instant now);
}
