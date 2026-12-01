package io.github.thiagojosetj.gym.identity.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Schema(description = "User email address", example = "athlete@flowgym.app")
        @NotBlank @Size(max = 254)
        String email,

        @Schema(description = "Account password")
        @NotBlank @Size(max = 128)
        String password,

        @Schema(description = "Optional client device label", example = "Galaxy S24+")
        @Size(max = 120)
        String deviceLabel
) {
}
