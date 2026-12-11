package io.github.thiagojosetj.gym.identity.application;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthPropertiesTest {

    @Test
    void rejectsShortSecretAndNonPositiveDurations() {
        assertThatThrownBy(() -> new AuthProperties(
                "too-short",
                "https://api.flowgym.local",
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ofDays(7),
                List.of()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new AuthProperties(
                "01234567890123456789012345678901",
                "https://api.flowgym.local",
                Duration.ZERO,
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ofDays(7),
                List.of()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new AuthProperties(
                "01234567890123456789012345678901",
                "https://api.flowgym.local",
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ZERO,
                List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void normalizesGoogleClientIds() {
        AuthProperties props = new AuthProperties(
                "01234567890123456789012345678901",
                "https://api.flowgym.local",
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ofDays(7),
                List.of(" client-a ", "", "client-a", "client-b"));

        assertThat(props.googleClientIds()).containsExactly("client-a", "client-b");
    }
}
