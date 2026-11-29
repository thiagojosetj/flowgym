package io.github.thiagojosetj.gym.domain.routine;

/**
 * One day inside a {@link Routine}: either a workout template or a rest day (DATABASE.md §3).
 */
public record RoutineSlot(int dayIndex, String templateId, String label) {

    public RoutineSlot {
        if (dayIndex < 0) {
            throw new IllegalArgumentException("dayIndex must be >= 0: " + dayIndex);
        }
        templateId = RoutineRules.normalizeOptional(templateId);
        label = RoutineRules.normalizeOptional(label);
        if (label != null && label.length() > RoutineRules.MAX_SLOT_LABEL_LENGTH) {
            throw new IllegalArgumentException(
                    "label exceeds " + RoutineRules.MAX_SLOT_LABEL_LENGTH + " chars");
        }
    }

    public static RoutineSlot workout(int dayIndex, String templateId, String label) {
        String requiredTemplateId = RoutineRules.requireNonEmpty(templateId, "templateId");
        return new RoutineSlot(dayIndex, requiredTemplateId, label);
    }

    public static RoutineSlot rest(int dayIndex, String label) {
        return new RoutineSlot(dayIndex, null, label);
    }

    public boolean isRest() {
        return templateId == null;
    }

    public boolean isWorkout() {
        return templateId != null;
    }
}
