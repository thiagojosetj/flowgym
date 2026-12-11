package io.github.thiagojosetj.gym.identity.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "flowgym.auth")
public record AuthProperties(
        String jwtSecret,
        String jwtIssuer,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Duration emailVerificationTtl,
        Duration passwordResetTtl,
        Duration expiredTokenRetention,
        List<String> googleClientIds
) {

    public static final int MIN_SECRET_BYTES = 32;

    public AuthProperties {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "flowgym.auth.jwt-secret must be at least " + MIN_SECRET_BYTES + " UTF-8 bytes.");
        }
        if (jwtIssuer == null || jwtIssuer.isBlank()) {
            throw new IllegalArgumentException("flowgym.auth.jwt-issuer must not be blank.");
        }
        requirePositive(accessTokenTtl, "flowgym.auth.access-token-ttl");
        requirePositive(refreshTokenTtl, "flowgym.auth.refresh-token-ttl");
        requirePositive(emailVerificationTtl, "flowgym.auth.email-verification-ttl");
        requirePositive(passwordResetTtl, "flowgym.auth.password-reset-ttl");
        requirePositive(expiredTokenRetention, "flowgym.auth.expired-token-retention");
        googleClientIds = googleClientIds == null
                ? List.of()
                : googleClientIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    public byte[] jwtSecretBytes() {
        return jwtSecret.getBytes(StandardCharsets.UTF_8);
    }

    private static void requirePositive(Duration value, String name) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive.");
        }
    }
}
