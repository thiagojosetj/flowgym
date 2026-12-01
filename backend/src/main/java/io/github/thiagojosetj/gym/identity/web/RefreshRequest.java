package io.github.thiagojosetj.gym.identity.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshRequest(
        @Schema(description = "Opaque refresh token")
        @NotBlank @Size(max = 512)
        String refreshToken,

        @Schema(description = "Optional updated client device label")
        @Size(max = 120)
        String deviceLabel
) {
}
