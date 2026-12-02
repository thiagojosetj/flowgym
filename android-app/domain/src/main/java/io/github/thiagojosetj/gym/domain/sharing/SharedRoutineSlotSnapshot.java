package io.github.thiagojosetj.gym.domain.sharing;

/**
 * Day slot inside a shared routine snapshot ({@code templateIndex == null} means rest day).
 */
public record SharedRoutineSlotSnapshot(
        int dayIndex,
        Integer templateIndex,
        String label) {

    public SharedRoutineSlotSnapshot {
        if (dayIndex < 0) {
            throw new IllegalArgumentException("dayIndex must be >= 0");
        }
        if (templateIndex != null && templateIndex < 0) {
            throw new IllegalArgumentException("templateIndex must be >= 0");
        }
        if (label != null) {
            String trimmed = label.trim();
            label = trimmed.isEmpty() ? null : trimmed;
        }
    }

    public boolean isRest() {
        return templateIndex == null;
    }
}
