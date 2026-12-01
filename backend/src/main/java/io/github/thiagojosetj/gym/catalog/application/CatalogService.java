package io.github.thiagojosetj.gym.catalog.application;

import io.github.thiagojosetj.gym.catalog.persistence.CatalogReleaseEntity;
import io.github.thiagojosetj.gym.catalog.persistence.CatalogReleaseRepository;
import io.github.thiagojosetj.gym.shared.domain.DomainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class CatalogService {

    private final CatalogReleaseRepository repository;
    private final ObjectMapper objectMapper;

    public CatalogService(CatalogReleaseRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public CatalogResult fetch(int sinceVersion) {
        if (sinceVersion < 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CATALOG_VERSION",
                    "sinceVersion must be zero or positive.");
        }
        CatalogReleaseEntity latest = repository.findTopByOrderByVersionDesc()
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "CATALOG_NOT_SEEDED",
                        "No catalog release is published yet."));
        if (sinceVersion >= latest.getVersion()) {
            return new CatalogResult(latest.getVersion(), true, latest.getChecksum(), null);
        }
        JsonNode catalogNode = objectMapper.readTree(latest.getPayload());
        return new CatalogResult(latest.getVersion(), false, latest.getChecksum(), catalogNode);
    }

    public record CatalogResult(
            int version,
            boolean upToDate,
            String checksum,
            JsonNode catalog) {
    }
}
