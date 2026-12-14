package io.github.thiagojosetj.gym.identity.application;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import io.github.thiagojosetj.gym.identity.domain.GoogleIdentity;
import io.github.thiagojosetj.gym.shared.domain.DomainException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NimbusGoogleIdTokenVerifierTest {

    private static final Instant NOW = Instant.parse("2026-12-01T15:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static RSAKey rsaKey;
    private static HttpServer jwksServer;
    private static String jwksUri;

    @BeforeAll
    static void startLocalJwksServer() throws Exception {
        rsaKey = new RSAKeyGenerator(2048).keyID("test-google-kid").generate();
        String jwkSetJson = new JWKSet(rsaKey.toPublicJWK()).toString();
        byte[] body = jwkSetJson.getBytes(StandardCharsets.UTF_8);

        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/certs", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        jwksServer.start();
        jwksUri = "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/certs";
    }

    @AfterAll
    static void stopLocalJwksServer() throws IOException {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Test
    void verifiesValidRs256GoogleIdToken() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithGoogleClients(List.of("flowgym-android-client")),
                jwksUri,
                FIXED_CLOCK);

        String token = signToken(
                "https://accounts.google.com",
                List.of("flowgym-android-client"),
                "google-sub-123",
                "athlete@gmail.com",
                true,
                "Thiago",
                NOW.plusSeconds(300));

        GoogleIdentity identity = verifier.verify(token);

        assertThat(identity.subject()).isEqualTo("google-sub-123");
        assertThat(identity.email()).isEqualTo("athlete@gmail.com");
        assertThat(identity.emailVerified()).isTrue();
        assertThat(identity.displayName()).isEqualTo("Thiago");
    }

    @Test
    void rejectsWrongAudienceWrongIssuerAndExpiredToken() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithGoogleClients(List.of("flowgym-android-client")),
                jwksUri,
                FIXED_CLOCK);

        String wrongAud = signToken(
                "https://accounts.google.com",
                List.of("other-client"),
                "google-sub-123",
                "athlete@gmail.com",
                true,
                null,
                NOW.plusSeconds(300));

        String wrongIssuer = signToken(
                "https://evil.example.com",
                List.of("flowgym-android-client"),
                "google-sub-123",
                "athlete@gmail.com",
                true,
                null,
                NOW.plusSeconds(300));

        String expired = signToken(
                "https://accounts.google.com",
                List.of("flowgym-android-client"),
                "google-sub-123",
                "athlete@gmail.com",
                true,
                null,
                NOW.minusSeconds(300));

        assertThatThrownBy(() -> verifier.verify(wrongAud))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code())
                .isEqualTo("INVALID_GOOGLE_TOKEN");

        assertThatThrownBy(() -> verifier.verify(wrongIssuer))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code())
                .isEqualTo("INVALID_GOOGLE_TOKEN");

        assertThatThrownBy(() -> verifier.verify(expired))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code())
                .isEqualTo("INVALID_GOOGLE_TOKEN");
    }

    @Test
    void returns503WhenGoogleClientIdsAreNotConfigured() {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithGoogleClients(List.of()),
                jwksUri,
                FIXED_CLOCK);

        assertThatThrownBy(() -> verifier.verify("any.jwt.token"))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void rejectsTokenMissingExpAndHandlesNonBooleanEmailVerifiedAndNonStringClaims()
            throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithGoogleClients(List.of("flowgym-android-client")),
                jwksUri,
                FIXED_CLOCK);

        String missingExp = signCustomToken(new JWTClaimsSet.Builder()
                .issuer("https://accounts.google.com")
                .audience(List.of("flowgym-android-client"))
                .subject("google-sub-no-exp")
                .issueTime(Date.from(NOW.minusSeconds(10)))
                .claim("email", "athlete@gmail.com")
                .claim("email_verified", true)
                .build());

        assertThatThrownBy(() -> verifier.verify(missingExp))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code())
                .isEqualTo("INVALID_GOOGLE_TOKEN");

        String nonBooleanVerifiedAndNonStringName = signCustomToken(new JWTClaimsSet.Builder()
                .issuer("https://accounts.google.com")
                .audience(List.of("flowgym-android-client"))
                .subject("google-sub-types")
                .issueTime(Date.from(NOW.minusSeconds(10)))
                .expirationTime(Date.from(NOW.plusSeconds(300)))
                .claim("email", "athlete@gmail.com")
                .claim("email_verified", "true")
                .claim("name", List.of("Not", "String"))
                .build());

        GoogleIdentity typed = verifier.verify(nonBooleanVerifiedAndNonStringName);
        assertThat(typed.emailVerified()).isFalse();
        assertThat(typed.displayName()).isNull();

        String nonStringEmail = signCustomToken(new JWTClaimsSet.Builder()
                .issuer("https://accounts.google.com")
                .audience(List.of("flowgym-android-client"))
                .subject("google-sub-num-email")
                .issueTime(Date.from(NOW.minusSeconds(10)))
                .expirationTime(Date.from(NOW.plusSeconds(300)))
                .claim("email", 12345)
                .claim("email_verified", true)
                .build());

        assertThatThrownBy(() -> verifier.verify(nonStringEmail))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).code())
                .isEqualTo("INVALID_GOOGLE_TOKEN");
    }

    private static String signCustomToken(JWTClaimsSet claimsSet) throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(rsaKey.getKeyID())
                        .type(JOSEObjectType.JWT)
                        .build(),
                claimsSet);
        jwt.sign(new RSASSASigner(rsaKey.toPrivateKey()));
        return jwt.serialize();
    }

    private static AuthProperties propertiesWithGoogleClients(List<String> clientIds) {
        return new AuthProperties(
                "01234567890123456789012345678901",
                "https://api.flowgym.test",
                Duration.ofMinutes(15),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(30),
                Duration.ofDays(7),
                clientIds);
    }

    private static String signToken(
            String issuer,
            List<String> audience,
            String subject,
            String email,
            boolean emailVerified,
            String name,
            Instant expiresAt) throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject(subject)
                .issueTime(Date.from(NOW.minusSeconds(10)))
                .expirationTime(Date.from(expiresAt))
                .claim("email", email)
                .claim("email_verified", emailVerified);
        if (name != null) {
            claims.claim("name", name);
        }
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(rsaKey.getKeyID())
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims.build());
        jwt.sign(new RSASSASigner(rsaKey.toPrivateKey()));
        return jwt.serialize();
    }
}
