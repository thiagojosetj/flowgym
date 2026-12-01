package io.github.thiagojosetj.gym.sync.web;

import io.github.thiagojosetj.gym.sync.application.SyncService;

import java.util.List;

public record SyncPullResponse(
        List<SyncRecordView> changes,
        long nextCursor,
        boolean hasMore,
        boolean resyncRequired,
        boolean fullSnapshot) {

    public static SyncPullResponse from(SyncService.PullResult result) {
        return new SyncPullResponse(
                result.changes().stream().map(SyncRecordView::from).toList(),
                result.nextCursor(),
                result.hasMore(),
                result.resyncRequired(),
                result.fullSnapshot());
    }
}
