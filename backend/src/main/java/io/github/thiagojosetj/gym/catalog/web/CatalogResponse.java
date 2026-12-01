package io.github.thiagojosetj.gym.catalog.web;

import io.github.thiagojosetj.gym.catalog.application.CatalogService;
import tools.jackson.databind.JsonNode;

public record CatalogResponse(
        int version,
        boolean upToDate,
        String checksum,
        JsonNode catalog) {

    public static CatalogResponse from(CatalogService.CatalogResult result) {
        return new CatalogResponse(
                result.version(),
                result.upToDate(),
                result.checksum(),
                result.catalog());
    }
}
