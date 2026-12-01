package io.github.thiagojosetj.gym.sync.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "flowgym.sync")
public record SyncProperties(
        Duration tombstoneRetention,
        int maxBatchSize,
        int defaultPullLimit,
        int maxPullLimit
) {

    public SyncProperties {
        if (tombstoneRetention == null || tombstoneRetention.isZero() || tombstoneRetention.isNegative()) {
            throw new IllegalArgumentException("flowgym.sync.tombstone-retention must be positive.");
        }
        if (maxBatchSize < 1) {
            throw new IllegalArgumentException("flowgym.sync.max-batch-size must be >= 1.");
        }
        if (defaultPullLimit < 1 || maxPullLimit < defaultPullLimit) {
            throw new IllegalArgumentException("Invalid flowgym.sync pull limits.");
        }
    }
}
