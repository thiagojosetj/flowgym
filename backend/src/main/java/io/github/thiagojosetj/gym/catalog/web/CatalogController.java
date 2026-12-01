package io.github.thiagojosetj.gym.catalog.web;

import io.github.thiagojosetj.gym.catalog.application.CatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/catalog", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Catalog", description = "Server-authoritative system exercise catalog (read-only)")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    @Operation(summary = "Fetch latest system catalog release if newer than the client's version")
    public CatalogResponse getCatalog(
            @RequestParam(name = "sinceVersion", defaultValue = "0") int sinceVersion) {
        return CatalogResponse.from(catalogService.fetch(sinceVersion));
    }
}
