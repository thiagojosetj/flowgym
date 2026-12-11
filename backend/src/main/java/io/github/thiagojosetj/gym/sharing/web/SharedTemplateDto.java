package io.github.thiagojosetj.gym.sharing.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SharedTemplateDto(
        @Size(max = 64) String sourceTemplateId,
        @NotBlank @Size(max = 60) String name,
        @Size(max = 500) String description,
        @Size(max = 1000) String notes,
        @Size(max = 30) List<@NotNull @Valid SharedGroupDto> groups,
        @NotEmpty @Size(max = 50) List<@NotNull @Valid SharedTemplateExerciseDto> exercises
) {
}
