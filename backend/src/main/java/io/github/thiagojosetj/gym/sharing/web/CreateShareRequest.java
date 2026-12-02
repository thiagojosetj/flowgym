package io.github.thiagojosetj.gym.sharing.web;

import io.github.thiagojosetj.gym.sharing.domain.ShareKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CreateShareRequest(
        @NotNull ShareKind kind,
        Boolean includePlannedWeights,
        Boolean includeNotes,
        @Min(1) @Max(3650) Integer expiresInDays,
        @Valid SharedTemplateDto template,
        @Valid SharedRoutineDto routine
) {
}
