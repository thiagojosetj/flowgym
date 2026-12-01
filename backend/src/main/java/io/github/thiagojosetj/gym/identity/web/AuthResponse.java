package io.github.thiagojosetj.gym.identity.web;

import io.github.thiagojosetj.gym.identity.application.AuthService;

import java.time.Instant;

public record AuthResponse(
        String tokenType,
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        Instant refreshTokenExpiresAt,
        UserResponse user
) {

    public static AuthResponse from(AuthService.AuthResult result) {
        return new AuthResponse(
                "Bearer",
                result.accessToken(),
                result.accessTokenExpiresAt(),
                result.refreshToken(),
                result.refreshTokenExpiresAt(),
                UserResponse.from(result.user()));
    }
}
