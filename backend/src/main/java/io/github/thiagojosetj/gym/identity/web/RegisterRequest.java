package io.github.thiagojosetj.gym.identity.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Schema(description = "User email address", example = "athlete@flowgym.app")
        @NotBlank @Size(max = 254)
        String email,

        @Schema(description = "Account password (8 characters to 72 UTF-8 bytes)")
        @NotBlank @Size(max = 128)
        String password,

        @Schema(description = "Optional display name", example = "Thiago")
        @Size(max = 120)
        String displayName,

        @Schema(description = "Optional client device label", example = "Galaxy S24+")
        @Size(max = 120)
        String deviceLabel
) {
}
