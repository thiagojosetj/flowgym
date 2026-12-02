package io.github.thiagojosetj.gym.sharing.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record SharedRoutineSlotDto(
        @Min(0) @Max(29) int dayIndex,
        @Min(0) @Max(29) Integer templateIndex,
        @Size(max = 40) String label
) {
}
