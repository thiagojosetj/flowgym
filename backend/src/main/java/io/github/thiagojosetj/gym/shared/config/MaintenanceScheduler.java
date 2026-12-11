package io.github.thiagojosetj.gym.shared.config;

import io.github.thiagojosetj.gym.identity.application.AuthTokenPurgeService;
import io.github.thiagojosetj.gym.sync.application.TombstonePurgeService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodic database hygiene runner executing sync tombstone purge and stale auth token purge.
 */
@Component
@ConditionalOnProperty(name = "flowgym.maintenance.scheduling-enabled", havingValue = "true")
public class MaintenanceScheduler {

    private final TombstonePurgeService tombstonePurgeService;
    private final AuthTokenPurgeService authTokenPurgeService;

    public MaintenanceScheduler(
            TombstonePurgeService tombstonePurgeService,
            AuthTokenPurgeService authTokenPurgeService) {
        this.tombstonePurgeService = tombstonePurgeService;
        this.authTokenPurgeService = authTokenPurgeService;
    }

    @Scheduled(cron = "${flowgym.maintenance.purge-cron:0 0 3 * * *}", zone = "UTC")
    public void runDailyPurge() {
        tombstonePurgeService.purgeExpiredTombstones();
        authTokenPurgeService.purgeExpiredTokens();
    }
}
