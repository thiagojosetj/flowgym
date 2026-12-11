package io.github.thiagojosetj.gym.sync.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SyncPushRequest(
        @NotNull @Size(max = 500) List<@NotNull @Valid SyncPushChangeRequest> changes
) {
}
