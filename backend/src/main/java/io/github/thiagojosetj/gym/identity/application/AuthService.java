package io.github.thiagojosetj.gym.identity.application;

import io.github.thiagojosetj.gym.identity.domain.AuthProvider;
import io.github.thiagojosetj.gym.identity.domain.EmailAddress;
import io.github.thiagojosetj.gym.identity.domain.GoogleIdentity;
import io.github.thiagojosetj.gym.identity.domain.IdentityErrorCode;
import io.github.thiagojosetj.gym.identity.domain.OpaqueTokenGenerator;
import io.github.thiagojosetj.gym.identity.domain.PasswordPolicy;
import io.github.thiagojosetj.gym.identity.domain.TokenHasher;
import io.github.thiagojosetj.gym.identity.persistence.AppUserEntity;
import io.github.thiagojosetj.gym.identity.persistence.AppUserRepository;
import io.github.thiagojosetj.gym.identity.persistence.EmailVerificationTokenEntity;
import io.github.thiagojosetj.gym.identity.persistence.EmailVerificationTokenRepository;
import io.github.thiagojosetj.gym.identity.persistence.PasswordResetTokenEntity;
import io.github.thiagojosetj.gym.identity.persistence.PasswordResetTokenRepository;
import io.github.thiagojosetj.gym.identity.persistence.RefreshTokenEntity;
import io.github.thiagojosetj.gym.identity.persistence.RefreshTokenRepository;
import io.github.thiagojosetj.gym.identity.persistence.UserCredentialEntity;
import io.github.thiagojosetj.gym.identity.persistence.UserCredentialRepository;
import io.github.thiagojosetj.gym.shared.domain.Ids;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final UserCredentialRepository credentialRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenRevocationService revocationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GoogleIdTokenVerifier googleIdTokenVerifier;
    private final EmailDispatcher emailDispatcher;
    private final AuthProperties properties;
    private final Clock clock;
    private final String dummyPasswordHash;

    public AuthService(
            AppUserRepository userRepository,
            UserCredentialRepository credentialRepository,
            RefreshTokenRepository refreshTokenRepository,
            EmailVerificationTokenRepository emailVerificationTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RefreshTokenRevocationService revocationService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            GoogleIdTokenVerifier googleIdTokenVerifier,
            EmailDispatcher emailDispatcher,
            AuthProperties properties,
            Clock clock) {
        this.userRepository = userRepository;
        this.credentialRepository = credentialRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.revocationService = revocationService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.googleIdTokenVerifier = googleIdTokenVerifier;
        this.emailDispatcher = emailDispatcher;
        this.properties = properties;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("flowgym-dummy-timing-guard");
    }

    @Transactional
    public AuthResult register(String rawEmail, String rawPassword, String displayName, String deviceLabel) {
        EmailAddress email = EmailAddress.parse(rawEmail);
        PasswordPolicy.validate(rawPassword);

        if (userRepository.existsByEmailNormalized(email.normalized())) {
            throw IdentityErrorCode.EMAIL_ALREADY_REGISTERED.exception();
        }

        Instant now = clock.instant();
        UUID userId = Ids.newUuid(clock);
        AppUserEntity user = new AppUserEntity(
                userId,
                email.raw(),
                email.normalized(),
                false,
                null,
                normalizeOptional(displayName),
                now,
                now);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw IdentityErrorCode.EMAIL_ALREADY_REGISTERED.exception();
        }

        String encodedPassword = passwordEncoder.encode(rawPassword);
        credentialRepository.save(UserCredentialEntity.password(
                Ids.newUuid(clock),
                userId,
                encodedPassword,
                now));

        issueAndDispatchVerification(userId, now);
        return issueSession(user, Ids.newUuid(clock), normalizeOptional(deviceLabel), now);
    }

    @Transactional
    public AuthResult login(String rawEmail, String rawPassword, String deviceLabel) {
        EmailAddress email = EmailAddress.parse(rawEmail);
        Instant now = clock.instant();

        Optional<AppUserEntity> maybeUser = userRepository
                .findByEmailNormalizedAndDeletedAtIsNull(email.normalized());
        Optional<UserCredentialEntity> maybeCredential = maybeUser.flatMap(user ->
                credentialRepository.findByUserIdAndProvider(user.getId(), AuthProvider.PASSWORD));

        if (maybeUser.isEmpty() || maybeCredential.isEmpty()) {
            passwordEncoder.matches(rawPassword == null ? "" : rawPassword, dummyPasswordHash);
            throw IdentityErrorCode.INVALID_CREDENTIALS.exception();
        }

        AppUserEntity user = maybeUser.get();
        UserCredentialEntity credential = maybeCredential.get();
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, credential.getPasswordHash())) {
            throw IdentityErrorCode.INVALID_CREDENTIALS.exception();
        }

        return issueSession(user, Ids.newUuid(clock), normalizeOptional(deviceLabel), now);
    }

    @Transactional
    public AuthResult loginWithGoogle(String rawIdToken, String deviceLabel) {
        GoogleIdentity identity = googleIdTokenVerifier.verify(rawIdToken);
        if (!identity.emailVerified()) {
            throw IdentityErrorCode.GOOGLE_EMAIL_UNVERIFIED.exception();
        }

        EmailAddress email = EmailAddress.parse(identity.email());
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
                userRepository.save(user);
            }
            credentialRepository.save(UserCredentialEntity.google(
                    Ids.newUuid(clock),
                    user.getId(),
                    identity.subject(),
                    now));
        }

        return issueSession(user, Ids.newUuid(clock), normalizeOptional(deviceLabel), now);
    }

    @Transactional
    public AuthResult refresh(String rawRefreshToken, String deviceLabel) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw IdentityErrorCode.REFRESH_TOKEN_INVALID.exception();
        }
        String hash = TokenHasher.sha256Hex(rawRefreshToken);
        RefreshTokenEntity existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(IdentityErrorCode.REFRESH_TOKEN_INVALID::exception);

        Instant now = clock.instant();
        if (existing.isRevoked() || existing.isReplaced()) {
            revocationService.revokeFamily(existing.getFamilyId(), now);
            throw IdentityErrorCode.REFRESH_TOKEN_REUSED.exception();
        }
        if (existing.isExpired(now)) {
            revocationService.revokeSingle(existing.getId(), now);
            throw IdentityErrorCode.REFRESH_TOKEN_EXPIRED.exception();
        }

        Optional<AppUserEntity> maybeUser = userRepository.findByIdAndDeletedAtIsNull(existing.getUserId());
        if (maybeUser.isEmpty()) {
            revocationService.revokeFamily(existing.getFamilyId(), now);
            throw IdentityErrorCode.REFRESH_TOKEN_INVALID.exception();
        }

        String nextRawRefresh = OpaqueTokenGenerator.nextToken();
        UUID nextId = Ids.newUuid(clock);
        Instant nextExpiresAt = now.plus(properties.refreshTokenTtl());
        String effectiveDevice = normalizeOptional(deviceLabel) != null
                ? normalizeOptional(deviceLabel)
                : existing.getDeviceLabel();

        RefreshTokenEntity replacement = new RefreshTokenEntity(
                nextId,
                existing.getUserId(),
                existing.getFamilyId(),
                TokenHasher.sha256Hex(nextRawRefresh),
                effectiveDevice,
                now,
                nextExpiresAt);

        refreshTokenRepository.saveAndFlush(replacement);
        int rotated = refreshTokenRepository.markRotatedIfActive(existing.getId(), nextId, now);
        if (rotated == 0) {
            revocationService.revokeFamily(existing.getFamilyId(), now);
            throw IdentityErrorCode.REFRESH_TOKEN_REUSED.exception();
        }

        AppUserEntity user = maybeUser.get();
        JwtService.IssuedAccessToken access = jwtService.issueAccessToken(user);
        return new AuthResult(
                access.token(),
                access.expiresAt(),
                nextRawRefresh,
                nextExpiresAt,
                toProfile(user));
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = TokenHasher.sha256Hex(rawRefreshToken);
        Instant now = clock.instant();
        refreshTokenRepository.findByTokenHash(hash)
                .ifPresent(token -> refreshTokenRepository.revokeFamily(token.getFamilyId(), now));
    }

    @Transactional
    public void logoutAll(UUID userId) {
        userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(IdentityErrorCode.ACCOUNT_NOT_FOUND::exception);
        refreshTokenRepository.revokeAllActiveByUserId(userId, clock.instant());
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw IdentityErrorCode.EMAIL_VERIFICATION_TOKEN_INVALID.exception();
        }
        String hash = TokenHasher.sha256Hex(rawToken);
        EmailVerificationTokenEntity token = emailVerificationTokenRepository.findByTokenHash(hash)
                .orElseThrow(IdentityErrorCode.EMAIL_VERIFICATION_TOKEN_INVALID::exception);
        if (token.isUsed()) {
            throw IdentityErrorCode.EMAIL_VERIFICATION_TOKEN_INVALID.exception();
        }
        Instant now = clock.instant();
        if (token.isExpired(now)) {
            throw IdentityErrorCode.EMAIL_VERIFICATION_TOKEN_EXPIRED.exception();
        }
        if (emailVerificationTokenRepository.markUsedIfUnused(token.getId(), now) == 0) {
            throw IdentityErrorCode.EMAIL_VERIFICATION_TOKEN_INVALID.exception();
        }
        AppUserEntity user = userRepository.findByIdAndDeletedAtIsNull(token.getUserId())
                .orElseThrow(IdentityErrorCode.EMAIL_VERIFICATION_TOKEN_INVALID::exception);

        user.markEmailVerified(now);
    }

    @Transactional
    public void resendVerification(UUID userId) {
        AppUserEntity user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(IdentityErrorCode.ACCOUNT_NOT_FOUND::exception);
        if (user.isEmailVerified()) {
            return;
        }
        Instant now = clock.instant();
        emailVerificationTokenRepository.invalidateUnusedByUserId(userId, now);
        issueAndDispatchVerification(userId, now);
    }

    @Transactional
    public void requestPasswordReset(String rawEmail) {
        EmailAddress email = EmailAddress.parse(rawEmail);
        Instant now = clock.instant();
        userRepository.findByEmailNormalizedAndDeletedAtIsNull(email.normalized())
                .ifPresent(user -> {
                    passwordResetTokenRepository.invalidateUnusedByUserId(user.getId(), now);
                    String rawToken = OpaqueTokenGenerator.nextToken();
                    Instant expiresAt = now.plus(properties.passwordResetTtl());
                    passwordResetTokenRepository.save(new PasswordResetTokenEntity(
                            Ids.newUuid(clock),
                            user.getId(),
                            TokenHasher.sha256Hex(rawToken),
                            expiresAt,
                            now));
                    emailDispatcher.sendPasswordReset(user.getId(), rawToken, expiresAt);
                });
    }

    @Transactional
    public void confirmPasswordReset(String rawToken, String newPassword) {
        PasswordPolicy.validate(newPassword);
        if (rawToken == null || rawToken.isBlank()) {
            throw IdentityErrorCode.PASSWORD_RESET_TOKEN_INVALID.exception();
        }
        String hash = TokenHasher.sha256Hex(rawToken);
        PasswordResetTokenEntity token = passwordResetTokenRepository.findByTokenHash(hash)
                .orElseThrow(IdentityErrorCode.PASSWORD_RESET_TOKEN_INVALID::exception);
        if (token.isUsed()) {
            throw IdentityErrorCode.PASSWORD_RESET_TOKEN_INVALID.exception();
        }
        Instant now = clock.instant();
        if (token.isExpired(now)) {
            throw IdentityErrorCode.PASSWORD_RESET_TOKEN_EXPIRED.exception();
        }
        if (passwordResetTokenRepository.markUsedIfUnused(token.getId(), now) == 0) {
            throw IdentityErrorCode.PASSWORD_RESET_TOKEN_INVALID.exception();
        }
        AppUserEntity user = userRepository.findByIdAndDeletedAtIsNull(token.getUserId())
                .orElseThrow(IdentityErrorCode.PASSWORD_RESET_TOKEN_INVALID::exception);

        String encodedPassword = passwordEncoder.encode(newPassword);
        Optional<UserCredentialEntity> existingPassword = credentialRepository
                .findByUserIdAndProvider(user.getId(), AuthProvider.PASSWORD);
        if (existingPassword.isPresent()) {
            existingPassword.get().updatePasswordHash(encodedPassword, now);
        } else {
            credentialRepository.save(UserCredentialEntity.password(
                    Ids.newUuid(clock),
                    user.getId(),
                    encodedPassword,
                    now));
        }

        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
    }

    @Transactional(readOnly = true)
    public UserProfileResult currentUser(UUID userId) {
        AppUserEntity user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(IdentityErrorCode.ACCOUNT_NOT_FOUND::exception);
        return toProfile(user);
    }

    private AuthResult issueSession(
            AppUserEntity user,
            UUID familyId,
            String deviceLabel,
            Instant now) {
        JwtService.IssuedAccessToken access = jwtService.issueAccessToken(user);
        String rawRefresh = OpaqueTokenGenerator.nextToken();
        Instant refreshExpiresAt = now.plus(properties.refreshTokenTtl());

        refreshTokenRepository.save(new RefreshTokenEntity(
                Ids.newUuid(clock),
                user.getId(),
                familyId,
                TokenHasher.sha256Hex(rawRefresh),
                deviceLabel,
                now,
                refreshExpiresAt));

        return new AuthResult(
                access.token(),
                access.expiresAt(),
                rawRefresh,
                refreshExpiresAt,
                toProfile(user));
    }

    private void issueAndDispatchVerification(UUID userId, Instant now) {
        String rawToken = OpaqueTokenGenerator.nextToken();
        Instant expiresAt = now.plus(properties.emailVerificationTtl());
        emailVerificationTokenRepository.save(new EmailVerificationTokenEntity(
                Ids.newUuid(clock),
                userId,
                TokenHasher.sha256Hex(rawToken),
                expiresAt,
                now));
        emailDispatcher.sendEmailVerification(userId, rawToken, expiresAt);
    }

    private UserProfileResult toProfile(AppUserEntity user) {
        List<AuthProvider> providers = credentialRepository.findAllByUserId(user.getId())
                .stream()
                .map(UserCredentialEntity::getProvider)
                .sorted()
                .toList();
        return new UserProfileResult(
                user.getId(),
                user.getEmail(),
                user.isEmailVerified(),
                user.getDisplayName(),
                providers,
                user.getCreatedAt());
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record UserProfileResult(
            UUID id,
            String email,
            boolean emailVerified,
            String displayName,
            List<AuthProvider> providers,
            Instant createdAt
    ) {
    }

    public record AuthResult(
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt,
            UserProfileResult user
    ) {
    }
}
