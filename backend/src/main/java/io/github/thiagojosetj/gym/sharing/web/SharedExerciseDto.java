package io.github.thiagojosetj.gym.sharing.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SharedExerciseDto(
        @Size(max = 80) String catalogCode,
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Size(max = 32) String trackingType,
        @NotBlank @Size(max = 32) String loadBasis,
        @Min(1) @Max(2) int implementCount,
        @NotBlank @Size(max = 32) String laterality,
        List<@NotBlank @Size(max = 80) String> primaryMuscleCodes,
        List<@NotBlank @Size(max = 80) String> secondaryMuscleCodes,
        List<@NotBlank @Size(max = 80) String> equipmentCodes,
        @Size(max = 500) String description,
        @Size(max = 2000) String instructions,
        @Size(max = 1000) String tips,
        @Size(max = 1000) String commonMistakes
) {
}
