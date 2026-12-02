package io.github.thiagojosetj.gym.sharing.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SharedGroupDto(
        @NotBlank @Size(max = 8) String label,
        @Size(max = 16) String techniqueCode,
        @Min(0) @Max(3600) int restAfterRoundSeconds,
        @Min(0) int position
) {
}
