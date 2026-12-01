package io.github.thiagojosetj.gym.sync.web;

import io.github.thiagojosetj.gym.shared.config.OpenApiConfig;
import io.github.thiagojosetj.gym.sync.application.SyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(path = "/api/v1/sync", produces = MediaType.APPLICATION_JSON_VALUE)
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Synchronization", description = "Offline-first aggregate push and cursor-based pull endpoints")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    @PostMapping("/push")
    @Operation(summary = "Push pending local aggregates and append-only events with optimistic conflict detection")
    public SyncPushResponse push(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SyncPushRequest request) {
        UUID ownerUserId = UUID.fromString(jwt.getSubject());
        List<SyncService.PushItemCommand> commands = request.changes().stream()
                .map(c -> new SyncService.PushItemCommand(
                        c.type(),
                        c.id(),
                        c.baseVersion(),
                        c.updatedAt(),
                        c.deleted(),
                        c.payload()))
                .toList();
        return SyncPushResponse.from(syncService.push(ownerUserId, commands));
    }

    @GetMapping("/pull")
    @Operation(summary = "Pull server changes since a monotonic cursor (or full snapshot when cursor=0)")
    public SyncPullResponse pull(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "cursor", defaultValue = "0") long cursor,
            @RequestParam(name = "limit", required = false) Integer limit) {
        UUID ownerUserId = UUID.fromString(jwt.getSubject());
        return SyncPullResponse.from(syncService.pull(ownerUserId, cursor, limit));
    }
}
