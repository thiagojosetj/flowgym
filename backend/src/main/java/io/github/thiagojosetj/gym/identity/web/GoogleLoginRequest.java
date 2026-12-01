package io.github.thiagojosetj.gym.identity.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GoogleLoginRequest(
        @Schema(description = "Google OIDC ID token from Credential Manager")
        @NotBlank @Size(max = 8192)
        String idToken,

        @Schema(description = "Optional client device label", example = "Galaxy S24+")
        @Size(max = 120)
        String deviceLabel
) {
}
