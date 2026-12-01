package io.github.thiagojosetj.gym.catalog.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CatalogReleaseRepository extends JpaRepository<CatalogReleaseEntity, Integer> {

    Optional<CatalogReleaseEntity> findTopByOrderByVersionDesc();
}
