package io.github.thiagojosetj.gym.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.scheduling.support.CronExpression;

/**
 * Configuration for periodic database hygiene jobs (sync tombstones and stale auth tokens).
 */
@ConfigurationProperties(prefix = "flowgym.maintenance")
public record MaintenanceProperties(
        boolean schedulingEnabled,
        String purgeCron
) {

    public MaintenanceProperties {
        if (purgeCron == null || purgeCron.isBlank() || !CronExpression.isValidExpression(purgeCron.trim())) {
            throw new IllegalArgumentException("flowgym.maintenance.purge-cron must be a valid Spring cron expression.");
        }
        purgeCron = purgeCron.trim();
    }
}
