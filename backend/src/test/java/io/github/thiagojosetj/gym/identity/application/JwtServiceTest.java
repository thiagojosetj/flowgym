package io.github.thiagojosetj.gym.identity.application;

import io.github.thiagojosetj.gym.identity.persistence.AppUserEntity;
import io.github.thiagojosetj.gym.shared.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    @Test
    void issuesVerifiableAccessTokenWithExpectedClaimsAndTtl() {
        Instant fixedNow = Instant.parse("2026-12-01T15:00:00Z");
        Clock clock = Clock.fixed(fixedNow, ZoneOffset.UTC);
        AuthProperties props = new AuthProperties(
                "01234567890123456789012345678901",
                "https://api.flowgym.test",
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ofDays(7),
                List.of());

        SecurityConfig securityConfig = new SecurityConfig();
        JwtEncoder encoder = securityConfig.jwtEncoder(props);
        JwtDecoder decoder = securityConfig.jwtDecoder(props, clock);
        JwtService jwtService = new JwtService(encoder, props, clock);

        UUID userId = UUID.fromString("01937f4e-7c00-7000-8000-000000000001");
        AppUserEntity user = new AppUserEntity(
                userId,
                "athlete@flowgym.app",
                "athlete@flowgym.app",
                true,
                fixedNow,
                "Thiago",
                fixedNow,
                fixedNow);

        JwtService.IssuedAccessToken issued = jwtService.issueAccessToken(user);
        Jwt decoded = decoder.decode(issued.token());

        assertThat(issued.expiresAt()).isEqualTo(fixedNow.plus(Duration.ofMinutes(15)));
        assertThat(decoded.getSubject()).isEqualTo(userId.toString());
        assertThat(decoded.getIssuer().toString()).isEqualTo("https://api.flowgym.test");
        assertThat(decoded.getIssuedAt()).isEqualTo(fixedNow);
        assertThat(decoded.getExpiresAt()).isEqualTo(fixedNow.plus(Duration.ofMinutes(15)));
        assertThat(decoded.<Boolean>getClaim("email_verified")).isTrue();
    }
}
