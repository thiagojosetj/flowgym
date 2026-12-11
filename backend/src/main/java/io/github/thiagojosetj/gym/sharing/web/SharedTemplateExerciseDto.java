package io.github.thiagojosetj.gym.sharing.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SharedTemplateExerciseDto(
        @Min(0) int position,
        @Min(0) Integer groupPosition,
        @Min(0) @Max(3600) int restSeconds,
        @Size(max = 1000) String notes,
        @NotBlank @Size(max = 32) String sideMode,
        @Size(max = 16) String techniqueCode,
        @NotNull @Valid SharedExerciseDto exercise,
        @NotEmpty @Size(max = 30) List<@NotNull @Valid SharedSetDto> sets
) {
}
