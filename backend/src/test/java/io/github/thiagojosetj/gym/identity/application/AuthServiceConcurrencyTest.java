package io.github.thiagojosetj.gym.identity.application;

import io.github.thiagojosetj.gym.identity.domain.IdentityErrorCode;
import io.github.thiagojosetj.gym.identity.domain.TokenHasher;
import io.github.thiagojosetj.gym.identity.persistence.AppUserEntity;
import io.github.thiagojosetj.gym.identity.persistence.AppUserRepository;
import io.github.thiagojosetj.gym.identity.persistence.EmailVerificationTokenEntity;
import io.github.thiagojosetj.gym.identity.persistence.EmailVerificationTokenRepository;
import io.github.thiagojosetj.gym.identity.persistence.PasswordResetTokenEntity;
import io.github.thiagojosetj.gym.identity.persistence.PasswordResetTokenRepository;
import io.github.thiagojosetj.gym.identity.persistence.RefreshTokenEntity;
import io.github.thiagojosetj.gym.identity.persistence.RefreshTokenRepository;
import io.github.thiagojosetj.gym.identity.persistence.UserCredentialRepository;
import io.github.thiagojosetj.gym.shared.config.SecurityConfig;
import io.github.thiagojosetj.gym.shared.domain.DomainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceConcurrencyTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T10:00:00Z");

    private AppUserRepository userRepository;
    private UserCredentialRepository credentialRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private EmailVerificationTokenRepository emailVerificationTokenRepository;
    private PasswordResetTokenRepository passwordResetTokenRepository;
    private GoogleIdTokenVerifier googleIdTokenVerifier;
    private EmailDispatcher emailDispatcher;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = Mockito.mock(AppUserRepository.class);
        credentialRepository = Mockito.mock(UserCredentialRepository.class);
        refreshTokenRepository = Mockito.mock(RefreshTokenRepository.class);
        emailVerificationTokenRepository = Mockito.mock(EmailVerificationTokenRepository.class);
        passwordResetTokenRepository = Mockito.mock(PasswordResetTokenRepository.class);
        googleIdTokenVerifier = Mockito.mock(GoogleIdTokenVerifier.class);
        emailDispatcher = Mockito.mock(EmailDispatcher.class);

        Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        AuthProperties props = new AuthProperties(
                "01234567890123456789012345678901",
                "https://api.flowgym.test",
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ofDays(7),
                List.of());
        JwtService jwtService = new JwtService(new SecurityConfig().jwtEncoder(props), props, clock);

        authService = new AuthService(
                userRepository,
                credentialRepository,
                refreshTokenRepository,
                emailVerificationTokenRepository,
                passwordResetTokenRepository,
                new RefreshTokenRevocationService(refreshTokenRepository),
                new GoogleAccountProvisioner(
                        userRepository, credentialRepository, refreshTokenRepository, jwtService, props, clock),
                PasswordEncoderFactories.createDelegatingPasswordEncoder(),
                jwtService,
                googleIdTokenVerifier,
                emailDispatcher,
                props,
                clock);
    }

    @Test
    void concurrentRefreshRaceRevokesFamilyAndThrowsReusedWhenAtomicRotateReturnsZero() {
        UUID userId = UUID.fromString("01937f4e-7c00-7000-8000-000000000010");
        UUID tokenId = UUID.fromString("01937f4e-7c00-7000-8000-000000000011");
        UUID familyId = UUID.fromString("01937f4e-7c00-7000-8000-000000000012");
        String rawRefresh = "opaque-refresh-token";

        RefreshTokenEntity active = new RefreshTokenEntity(
                tokenId,
                userId,
                familyId,
                TokenHasher.sha256Hex(rawRefresh),
                "Pixel 9",
                FIXED_NOW.minusSeconds(60),
                FIXED_NOW.plusSeconds(3600));
        AppUserEntity user = new AppUserEntity(
                userId, "athlete@flowgym.app", "athlete@flowgym.app",
                true, FIXED_NOW, "Athlete", FIXED_NOW, FIXED_NOW);

        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex(rawRefresh)))
                .thenReturn(Optional.of(active));
        when(userRepository.findByIdAndDeletedAtIsNull(userId))
                .thenReturn(Optional.of(user));
        when(refreshTokenRepository.markRotatedIfActive(eq(tokenId), any(UUID.class), eq(FIXED_NOW)))
                .thenReturn(0);

        assertThatThrownBy(() -> authService.refresh(rawRefresh, "Pixel 9"))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).code())
                .isEqualTo(IdentityErrorCode.REFRESH_TOKEN_REUSED.name());

        verify(refreshTokenRepository).revokeFamily(familyId, FIXED_NOW);
    }

    @Test
    void concurrentEmailVerificationRaceRejectsSecondConsumerWhenAtomicUpdateReturnsZero() {
        UUID userId = UUID.fromString("01937f4e-7c00-7000-8000-000000000020");
        UUID tokenId = UUID.fromString("01937f4e-7c00-7000-8000-000000000021");
        String rawToken = "opaque-verify-token";

        EmailVerificationTokenEntity token = new EmailVerificationTokenEntity(
                tokenId,
                userId,
                TokenHasher.sha256Hex(rawToken),
                FIXED_NOW.plusSeconds(600),
                FIXED_NOW.minusSeconds(60));

        AppUserEntity user = new AppUserEntity(
                userId, "verify@flowgym.app", "verify@flowgym.app",
                false, null, "Athlete", FIXED_NOW, FIXED_NOW);
        when(userRepository.findByIdAndDeletedAtIsNull(userId))
                .thenReturn(Optional.of(user));
        when(emailVerificationTokenRepository.findByTokenHash(TokenHasher.sha256Hex(rawToken)))
                .thenReturn(Optional.of(token));
        when(emailVerificationTokenRepository.markUsedIfUnused(tokenId, FIXED_NOW))
                .thenReturn(0);

        assertThatThrownBy(() -> authService.verifyEmail(rawToken))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).code())
                .isEqualTo(IdentityErrorCode.EMAIL_VERIFICATION_TOKEN_INVALID.name());

        verify(userRepository, never()).findByIdAndDeletedAtIsNull(any());
    }

    @Test
    void concurrentPasswordResetRaceRejectsSecondConsumerWhenAtomicUpdateReturnsZero() {
        UUID userId = UUID.fromString("01937f4e-7c00-7000-8000-000000000030");
        UUID tokenId = UUID.fromString("01937f4e-7c00-7000-8000-000000000031");
        String rawToken = "opaque-reset-token";

        PasswordResetTokenEntity token = new PasswordResetTokenEntity(
                tokenId,
                userId,
                TokenHasher.sha256Hex(rawToken),
                FIXED_NOW.plusSeconds(600),
                FIXED_NOW.minusSeconds(60));

        AppUserEntity user = new AppUserEntity(
                userId, "reset@flowgym.app", "reset@flowgym.app",
                true, FIXED_NOW, "Athlete", FIXED_NOW, FIXED_NOW);
        when(userRepository.findByIdAndDeletedAtIsNull(userId))
                .thenReturn(Optional.of(user));
        when(passwordResetTokenRepository.findByTokenHash(TokenHasher.sha256Hex(rawToken)))
                .thenReturn(Optional.of(token));
        when(passwordResetTokenRepository.markUsedIfUnused(tokenId, FIXED_NOW))
                .thenReturn(0);

        assertThatThrownBy(() -> authService.confirmPasswordReset(rawToken, "NewStrongPass123"))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).code())
                .isEqualTo(IdentityErrorCode.PASSWORD_RESET_TOKEN_INVALID.name());

        verify(credentialRepository, never()).findByUserIdAndProvider(any(), any());
        verify(refreshTokenRepository, never()).revokeAllActiveByUserId(any(), any());
        assertThat(token.isUsed()).isFalse();
    }
}
