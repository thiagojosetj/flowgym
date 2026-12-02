package io.github.thiagojosetj.gym.sharing.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record SharedSetDto(
        @Min(0) int position,
        @Min(0) @Max(500) Integer targetRepsMin,
        @Min(0) @Max(500) Integer targetRepsMax,
        @Min(-500000) @Max(2000000) Long targetWeightGrams,
        @Min(0) @Max(86400) Integer targetDurationSeconds,
        @Min(0) @Max(3600) Integer restSeconds,
        @Size(max = 16) String techniqueCode
) {
}
