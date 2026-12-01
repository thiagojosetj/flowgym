package io.github.thiagojosetj.gym.sync.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record SyncPushChangeRequest(
        @NotBlank String type,
        @NotBlank @Size(max = 128) String id,
        Long baseVersion,
        @NotNull Instant updatedAt,
        boolean deleted,
        @NotNull JsonNode payload
) {
}
