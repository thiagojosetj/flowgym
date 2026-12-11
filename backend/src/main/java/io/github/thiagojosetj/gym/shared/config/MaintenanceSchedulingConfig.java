package io.github.thiagojosetj.gym.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "flowgym.maintenance.scheduling-enabled", havingValue = "true")
public class MaintenanceSchedulingConfig {
}
