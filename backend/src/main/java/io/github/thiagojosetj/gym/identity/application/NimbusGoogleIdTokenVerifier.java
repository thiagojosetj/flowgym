package io.github.thiagojosetj.gym.identity.application;

import io.github.thiagojosetj.gym.identity.domain.GoogleIdentity;
import io.github.thiagojosetj.gym.identity.domain.IdentityErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Verifies Google OIDC ID tokens against Google's JWK Set using Nimbus.
 */
@Component
public class NimbusGoogleIdTokenVerifier implements GoogleIdTokenVerifier {

    public static final String GOOGLE_JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final Set<String> ALLOWED_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com");

    private final AuthProperties properties;
    private final JwtDecoder jwtDecoder;

    @Autowired
    public NimbusGoogleIdTokenVerifier(AuthProperties properties, Clock clock) {
        this(properties, GOOGLE_JWKS_URI, clock);
    }

    NimbusGoogleIdTokenVerifier(AuthProperties properties, String jwksUri, Clock clock) {
        this.properties = properties;
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(buildValidator(properties, clock));
        this.jwtDecoder = decoder;
    }

    static OAuth2TokenValidator<Jwt> buildValidator(AuthProperties properties, Clock clock) {
        JwtTimestampValidator timestampValidator = new JwtTimestampValidator(Duration.ofSeconds(60));
        timestampValidator.setClock(clock);
        OAuth2TokenValidator<Jwt> issuerAndAudienceValidator = jwt -> {
            if (jwt.getExpiresAt() == null) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Google token missing exp claim", null));
            }
            String issuer = jwt.getIssuer() != null
                    ? jwt.getIssuer().toString()
                    : jwt.getClaimAsString("iss");
            if (issuer == null || !ALLOWED_ISSUERS.contains(issuer)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Unexpected Google issuer", null));
            }
            List<String> audiences = jwt.getAudience();
            if (audiences == null || audiences.stream().noneMatch(properties.googleClientIds()::contains)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Google token audience mismatch", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
        return new DelegatingOAuth2TokenValidator<>(timestampValidator, issuerAndAudienceValidator);
    }

    @Override
    public GoogleIdentity verify(String rawIdToken) {
        if (properties.googleClientIds().isEmpty()) {
            throw IdentityErrorCode.GOOGLE_AUTH_UNAVAILABLE.exception();
        }
        if (rawIdToken == null || rawIdToken.isBlank()) {
            throw IdentityErrorCode.INVALID_GOOGLE_TOKEN.exception();
        }
        final Jwt jwt;
        try {
            jwt = jwtDecoder.decode(rawIdToken);
        } catch (JwtException ex) {
            throw IdentityErrorCode.INVALID_GOOGLE_TOKEN.exception();
        }
        String subject = jwt.getSubject();
        Object rawEmail = jwt.getClaims().get("email");
        String email = rawEmail instanceof String s ? s : null;
        boolean emailVerified = Boolean.TRUE.equals(jwt.getClaims().get("email_verified"));
        if (subject == null || subject.isBlank() || email == null || email.isBlank()) {
            throw IdentityErrorCode.INVALID_GOOGLE_TOKEN.exception();
        }
        Object rawName = jwt.getClaims().get("name");
        String displayName = rawName instanceof String s ? s : null;
        return new GoogleIdentity(subject, email, emailVerified, displayName);
    }
}
