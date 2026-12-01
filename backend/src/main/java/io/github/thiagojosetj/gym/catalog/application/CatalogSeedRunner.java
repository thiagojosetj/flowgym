package io.github.thiagojosetj.gym.catalog.application;

import io.github.thiagojosetj.gym.catalog.persistence.CatalogReleaseEntity;
import io.github.thiagojosetj.gym.catalog.persistence.CatalogReleaseRepository;
import io.github.thiagojosetj.gym.identity.domain.TokenHasher;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

/**
 * Seeds the authoritative bundled system catalog (v3) into PostgreSQL on start-up (docs/SYNC.md §8).
 */
@Component
public class CatalogSeedRunner implements ApplicationRunner {

    private static final String RESOURCE_PATH = "catalog/catalog-v3.json";

    private final CatalogReleaseRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public CatalogSeedRunner(
            CatalogReleaseRepository repository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        ClassPathResource resource = new ClassPathResource(RESOURCE_PATH);
        String rawJson;
        try (InputStream in = resource.getInputStream()) {
            rawJson = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        JsonNode root = objectMapper.readTree(rawJson);
        int version = root.path("version").asInt(0);
        if (version < 1) {
            throw new IllegalStateException("Bundled catalog resource has invalid version: " + version);
        }
        if (repository.existsById(version)) {
            return;
        }
        String canonicalJson = objectMapper.writeValueAsString(root);
        String checksum = TokenHasher.sha256Hex(canonicalJson);
        repository.save(new CatalogReleaseEntity(version, checksum, canonicalJson, clock.instant()));
    }
}
