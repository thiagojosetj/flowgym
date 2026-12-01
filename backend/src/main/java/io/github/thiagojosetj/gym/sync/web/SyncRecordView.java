package io.github.thiagojosetj.gym.sync.web;

import io.github.thiagojosetj.gym.sync.application.SyncService;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record SyncRecordView(
        String type,
        String id,
        long serverVersion,
        Instant updatedAt,
        boolean deleted,
        JsonNode payload) {

    public static SyncRecordView from(SyncService.SyncRecordData data) {
        return new SyncRecordView(
                data.type(),
                data.id(),
                data.serverVersion(),
                data.updatedAt(),
                data.deleted(),
                data.payload());
    }
}
