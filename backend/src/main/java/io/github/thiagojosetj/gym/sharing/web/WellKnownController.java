package io.github.thiagojosetj.gym.sharing.web;

import io.github.thiagojosetj.gym.sharing.application.AppLinksProperties;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Serves Android Digital Asset Links for HTTPS App Links verification.
 */
@RestController
@Hidden
public class WellKnownController {

    private static final List<String> RELATIONS = List.of("delegate_permission/common.handle_all_urls");

    private final AppLinksProperties properties;

    public WellKnownController(AppLinksProperties properties) {
        this.properties = properties;
    }

    @GetMapping(path = "/.well-known/assetlinks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<AssetLinkStatement>> assetLinks() {
        List<String> fingerprints = properties.parsedFingerprints();
        List<AssetLinkStatement> body = fingerprints.isEmpty()
                ? List.of()
                : List.of(new AssetLinkStatement(
                        RELATIONS,
                        new AssetTarget("android_app", properties.androidPackage(), fingerprints)));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(body);
    }

    public record AssetLinkStatement(
            List<String> relation,
            AssetTarget target
    ) {
    }

    public record AssetTarget(
            String namespace,
            String package_name,
            List<String> sha256_cert_fingerprints
    ) {
    }
}
