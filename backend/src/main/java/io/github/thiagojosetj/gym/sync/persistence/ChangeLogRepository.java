package io.github.thiagojosetj.gym.sync.persistence;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ChangeLogRepository extends JpaRepository<ChangeLogEntity, Long> {

    List<ChangeLogEntity> findByOwnerUserIdAndSeqGreaterThanOrderBySeqAsc(
            UUID ownerUserId,
            long seq,
            Pageable pageable);

    @Query("SELECT COALESCE(MAX(c.seq), 0) FROM ChangeLogEntity c WHERE c.ownerUserId = :ownerUserId")
    long findMaxSeqByOwnerUserId(@Param("ownerUserId") UUID ownerUserId);
}
