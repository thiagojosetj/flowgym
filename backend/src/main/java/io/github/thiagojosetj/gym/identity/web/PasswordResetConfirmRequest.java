package io.github.thiagojosetj.gym.identity.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetConfirmRequest(
        @Schema(description = "Opaque password reset token")
        @NotBlank @Size(max = 512)
        String token,

        @Schema(description = "New account password (8 characters to 72 UTF-8 bytes)")
        @NotBlank @Size(max = 128)
        String newPassword
) {
}
