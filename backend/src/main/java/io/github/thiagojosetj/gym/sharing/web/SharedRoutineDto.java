package io.github.thiagojosetj.gym.sharing.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SharedRoutineDto(
        @Size(max = 64) String sourceRoutineId,
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Size(max = 16) String kind,
        @NotEmpty @Size(max = 30) List<@NotNull @Valid SharedRoutineSlotDto> slots,
        @NotEmpty @Size(max = 30) List<@NotNull @Valid SharedTemplateDto> templates
) {
}
