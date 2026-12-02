package io.github.thiagojosetj.gym.sharing.web;

import io.github.thiagojosetj.gym.shared.config.OpenApiConfig;
import io.github.thiagojosetj.gym.sharing.application.SharingService;
import io.github.thiagojosetj.gym.sharing.domain.ShareKind;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(path = "/api/v1/shares", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Sharing", description = "Immutable shared workout template and routine snapshots")
public class ShareController {

    private final SharingService sharingService;

    public ShareController(SharingService sharingService) {
        this.sharingService = sharingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
    @Operation(summary = "Publish an immutable share link and short code for a template or routine")
    public ShareSummaryResponse createShare(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateShareRequest request) {
        UUID ownerUserId = UUID.fromString(jwt.getSubject());
        return sharingService.createShare(ownerUserId, request);
    }

    @GetMapping
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
    @Operation(summary = "List share links created by the authenticated user")
    public List<ShareSummaryResponse> listMyShares(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "kind", required = false) ShareKind kind,
            @RequestParam(name = "sourceId", required = false) String sourceId) {
        UUID ownerUserId = UUID.fromString(jwt.getSubject());
        return sharingService.listMyShares(ownerUserId, kind, sourceId);
    }

    @GetMapping("/{codeOrToken}")
    @Operation(summary = "Resolve an active shared template or routine snapshot by short code or opaque token")
    public ResolvedShareResponse resolveShare(@PathVariable("codeOrToken") String codeOrToken) {
        return sharingService.resolveShare(codeOrToken);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
    @Operation(summary = "Revoke a share link owned by the authenticated user")
    public void revokeShare(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("id") UUID id) {
        UUID ownerUserId = UUID.fromString(jwt.getSubject());
        sharingService.revokeShare(ownerUserId, id);
    }
}
