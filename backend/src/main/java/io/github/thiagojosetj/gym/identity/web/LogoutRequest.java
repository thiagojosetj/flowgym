package io.github.thiagojosetj.gym.identity.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LogoutRequest(
        @Schema(description = "Opaque refresh token to revoke")
        @NotBlank @Size(max = 512)
        String refreshToken
) {
}
