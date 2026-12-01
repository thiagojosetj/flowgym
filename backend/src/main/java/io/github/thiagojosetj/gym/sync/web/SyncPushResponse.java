package io.github.thiagojosetj.gym.sync.web;

import io.github.thiagojosetj.gym.sync.application.SyncService;
import io.github.thiagojosetj.gym.sync.domain.SyncPushStatus;

import java.time.Instant;
import java.util.List;

public record SyncPushResponse(List<SyncPushItemResponse> results) {

    public static SyncPushResponse from(List<SyncService.PushItemResult> results) {
        return new SyncPushResponse(results.stream().map(SyncPushItemResponse::from).toList());
    }

    public record SyncPushItemResponse(
            String type,
            String id,
            SyncPushStatus status,
            long serverVersion,
            Instant serverUpdatedAt,
            Long previousServerVersion,
            SyncRecordView serverRecord) {

        public static SyncPushItemResponse from(SyncService.PushItemResult item) {
            return new SyncPushItemResponse(
                    item.type(),
                    item.id(),
                    item.status(),
                    item.serverVersion(),
                    item.serverUpdatedAt(),
                    item.previousServerVersion(),
                    item.serverRecord() == null ? null : SyncRecordView.from(item.serverRecord()));
        }
    }
}
