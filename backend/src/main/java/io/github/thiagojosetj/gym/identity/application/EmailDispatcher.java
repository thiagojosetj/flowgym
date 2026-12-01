package io.github.thiagojosetj.gym.identity.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Abstraction for outbound account emails (verification and password reset).
 */
public interface EmailDispatcher {

    void sendEmailVerification(UUID userId, String rawToken, Instant expiresAt);

    void sendPasswordReset(UUID userId, String rawToken, Instant expiresAt);
}
