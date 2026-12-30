package io.github.thiagojosetj.gym.identity.application;

import io.github.thiagojosetj.gym.identity.domain.AuthProvider;
import io.github.thiagojosetj.gym.identity.domain.EmailAddress;
import io.github.thiagojosetj.gym.identity.domain.GoogleIdentity;
import io.github.thiagojosetj.gym.identity.domain.IdentityErrorCode;
import io.github.thiagojosetj.gym.identity.domain.OpaqueTokenGenerator;
import io.github.thiagojosetj.gym.identity.domain.TokenHasher;
import io.github.thiagojosetj.gym.identity.persistence.AppUserEntity;
import io.github.thiagojosetj.gym.identity.persistence.AppUserRepository;
import io.github.thiagojosetj.gym.identity.persistence.RefreshTokenEntity;
import io.github.thiagojosetj.gym.identity.persistence.RefreshTokenRepository;
import io.github.thiagojosetj.gym.identity.persistence.UserCredentialEntity;
import io.github.thiagojosetj.gym.identity.persistence.UserCredentialRepository;
import io.github.thiagojosetj.gym.shared.domain.Ids;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Executes Google account lookup, provisioning, or linking in its own {@code REQUIRES_NEW}
 * transaction so concurrent first-time logins hitting unique constraints can be retried cleanly
 * without poisoning the outer transaction ({@code 25P02}).
 */
@Component
public class GoogleAccountProvisioner {

    private final AppUserRepository userRepository;
    private final UserCredentialRepository credentialRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final AuthProperties properties;
    private final Clock clock;

    public GoogleAccountProvisioner(
            AppUserRepository userRepository,
            UserCredentialRepository credentialRepository,
            RefreshTokenRepository refreshTokenRepository,
            JwtService jwtService,
            AuthProperties properties,
            Clock clock) {
        this.userRepository = userRepository;
        this.credentialRepository = credentialRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuthService.AuthResult loginOrProvision(
            GoogleIdentity identity,
            EmailAddress email,
            String deviceLabel) {
        Instant now = clock.instant();
        Optional<UserCredentialEntity> existingGoogle = credentialRepository
                .findByProviderAndProviderSubject(AuthProvider.GOOGLE, identity.subject());

        AppUserEntity user;
        if (existingGoogle.isPresent()) {
            user = userRepository.findByIdAndDeletedAtIsNull(existingGoogle.get().getUserId())
                    .orElseThrow(IdentityErrorCode.INVALID_CREDENTIALS::exception);
            user.markEmailVerified(now);
            user.setDisplayNameIfMissing(identity.displayName(), now);
        } else {
            Optional<AppUserEntity> existingByEmail = userRepository
                    .findByEmailNormalizedAndDeletedAtIsNull(email.normalized());
            if (existingByEmail.isPresent()) {
                user = existingByEmail.get();
                user.markEmailVerified(now);
                user.setDisplayNameIfMissing(identity.displayName(), now);
            } else {
                if (userRepository.existsByEmailNormalized(email.normalized())) {
                    throw IdentityErrorCode.INVALID_CREDENTIALS.exception();
                }
                user = new AppUserEntity(
                        Ids.newUuid(clock),
                        email.raw(),
                        email.normalized(),
                        true,
                        now,
                        normalizeOptional(identity.displayName()),
                        now,
                        now);
                userRepository.saveAndFlush(user);
            }
            credentialRepository.saveAndFlush(UserCredentialEntity.google(
                    Ids.newUuid(clock),
                    user.getId(),
                    identity.subject(),
                    now));
        }

        JwtService.IssuedAccessToken access = jwtService.issueAccessToken(user);
        String rawRefresh = OpaqueTokenGenerator.nextToken();
        Instant refreshExpiresAt = now.plus(properties.refreshTokenTtl());
        refreshTokenRepository.save(new RefreshTokenEntity(
                Ids.newUuid(clock),
                user.getId(),
                Ids.newUuid(clock),
                TokenHasher.sha256Hex(rawRefresh),
                deviceLabel,
                now,
                refreshExpiresAt));

        List<AuthProvider> providers = credentialRepository.findAllByUserId(user.getId())
                .stream()
                .map(UserCredentialEntity::getProvider)
                .sorted()
                .toList();
        return new AuthService.AuthResult(
                access.token(),
                access.expiresAt(),
                rawRefresh,
                refreshExpiresAt,
                new AuthService.UserProfileResult(
                        user.getId(),
                        user.getEmail(),
                        user.isEmailVerified(),
                        user.getDisplayName(),
                        providers,
                        user.getCreatedAt()));
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
