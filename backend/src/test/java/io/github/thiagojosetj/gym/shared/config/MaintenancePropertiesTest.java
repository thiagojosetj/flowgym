package io.github.thiagojosetj.gym.shared.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MaintenancePropertiesTest {

    @Test
    void acceptsAndTrimsValidCronExpressionAndRejectsInvalidOnes() {
        MaintenanceProperties valid = new MaintenanceProperties(true, "  0 0 3 * * *  ");
        assertThat(valid.schedulingEnabled()).isTrue();
        assertThat(valid.purgeCron()).isEqualTo("0 0 3 * * *");

        assertThatThrownBy(() -> new MaintenanceProperties(true, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MaintenanceProperties(true, "   "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MaintenanceProperties(true, "not-a-cron"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
