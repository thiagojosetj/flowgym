package io.github.thiagojosetj.gym.identity.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetRequest(
        @Schema(description = "Email address of the account requesting a reset", example = "athlete@flowgym.app")
        @NotBlank @Size(max = 254)
        String email
) {
}
