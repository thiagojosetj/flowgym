package io.github.thiagojosetj.gym;

import io.github.thiagojosetj.gym.identity.application.EmailDispatcher;
import io.github.thiagojosetj.gym.identity.application.GoogleIdTokenVerifier;
import io.github.thiagojosetj.gym.identity.domain.GoogleIdentity;
import io.github.thiagojosetj.gym.identity.domain.IdentityErrorCode;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@TestConfiguration
class TestDoublesConfig {

    @Bean
    @Primary
    MutableTestClock mutableTestClock() {
        return new MutableTestClock(Instant.parse("2026-12-01T15:00:00Z"));
    }

    @Bean
    @Primary
    RecordingEmailDispatcher recordingEmailDispatcher() {
        return new RecordingEmailDispatcher();
    }

    @Bean
    @Primary
    StubGoogleIdTokenVerifier stubGoogleIdTokenVerifier() {
        return new StubGoogleIdTokenVerifier();
    }

    static final class MutableTestClock extends Clock {

        private final AtomicReference<Instant> current;

        MutableTestClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void reset(Instant instant) {
            current.set(instant);
        }

        void advance(Duration duration) {
            current.updateAndGet(now -> now.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }

    static final class RecordingEmailDispatcher implements EmailDispatcher {

        private final Map<UUID, String> verificationTokens = new ConcurrentHashMap<>();
        private final Map<UUID, String> passwordResetTokens = new ConcurrentHashMap<>();

        @Override
        public void sendEmailVerification(UUID userId, String rawToken, Instant expiresAt) {
            verificationTokens.put(userId, rawToken);
        }

        @Override
        public void sendPasswordReset(UUID userId, String rawToken, Instant expiresAt) {
            passwordResetTokens.put(userId, rawToken);
        }

        String verificationTokenFor(UUID userId) {
            return verificationTokens.get(userId);
        }

        String passwordResetTokenFor(UUID userId) {
            return passwordResetTokens.get(userId);
        }

        int passwordResetCount() {
            return passwordResetTokens.size();
        }

        void clear() {
            verificationTokens.clear();
            passwordResetTokens.clear();
        }
    }

    static final class StubGoogleIdTokenVerifier implements GoogleIdTokenVerifier {

        private final Map<String, GoogleIdentity> tokens = new ConcurrentHashMap<>();

        void registerToken(String rawIdToken, GoogleIdentity identity) {
            tokens.put(rawIdToken, identity);
        }

        void clear() {
            tokens.clear();
        }

        @Override
        public GoogleIdentity verify(String rawIdToken) {
            GoogleIdentity identity = tokens.get(rawIdToken);
            if (identity == null) {
                throw IdentityErrorCode.INVALID_GOOGLE_TOKEN.exception();
            }
            return identity;
        }
    }
}
