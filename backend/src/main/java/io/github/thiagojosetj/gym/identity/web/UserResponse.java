package io.github.thiagojosetj.gym.identity.web;

import io.github.thiagojosetj.gym.identity.application.AuthService;
import io.github.thiagojosetj.gym.identity.domain.AuthProvider;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        boolean emailVerified,
        String displayName,
        List<AuthProvider> providers,
        Instant createdAt
) {

    public static UserResponse from(AuthService.UserProfileResult profile) {
        return new UserResponse(
                profile.id(),
                profile.email(),
                profile.emailVerified(),
                profile.displayName(),
                profile.providers(),
                profile.createdAt());
    }
}
