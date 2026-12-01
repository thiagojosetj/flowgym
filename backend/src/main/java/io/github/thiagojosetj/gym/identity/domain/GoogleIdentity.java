package io.github.thiagojosetj.gym.identity.domain;

public record GoogleIdentity(
        String subject,
        String email,
        boolean emailVerified,
        String displayName
) {
}
