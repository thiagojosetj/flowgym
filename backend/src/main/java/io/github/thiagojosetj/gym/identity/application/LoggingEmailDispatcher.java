package io.github.thiagojosetj.gym.identity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Default non-SMTP dispatcher that records only non-sensitive metadata (user UUID and expiry),
 * never raw tokens or email addresses (SYNC.md §9).
 */
@Component
public class LoggingEmailDispatcher implements EmailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailDispatcher.class);

    @Override
    public void sendEmailVerification(UUID userId, String rawToken, Instant expiresAt) {
        log.info("Queued email_verification userId={} expiresAt={}", userId, expiresAt);
    }

    @Override
    public void sendPasswordReset(UUID userId, String rawToken, Instant expiresAt) {
        log.info("Queued password_reset userId={} expiresAt={}", userId, expiresAt);
    }
}
