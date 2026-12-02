package io.github.thiagojosetj.gym.sharing.web;

public record ShareSnapshotPayload(
        SharedTemplateDto template,
        SharedRoutineDto routine
) {
}
