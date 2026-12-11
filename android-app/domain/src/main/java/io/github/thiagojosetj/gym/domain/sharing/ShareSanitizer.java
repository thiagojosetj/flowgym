package io.github.thiagojosetj.gym.domain.sharing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Strips planned weights and permanent notes unless explicitly opted in (PRODUCT_SPEC §14 & Q4).
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public final class ShareSanitizer {

    private ShareSanitizer() {
    }

    public static SharedTemplateSnapshot sanitizeTemplate(SharedTemplateSnapshot raw,
                                                          boolean includePlannedWeights,
                                                          boolean includeNotes) {
        Objects.requireNonNull(raw, "raw template is required");
        List<SharedTemplateExerciseSnapshot> exercises = new ArrayList<>(raw.exercises().size());
        for (SharedTemplateExerciseSnapshot ex : raw.exercises()) {
            List<SharedSetSnapshot> sets = new ArrayList<>(ex.sets().size());
            for (SharedSetSnapshot s : ex.sets()) {
                sets.add(includePlannedWeights ? s : s.withoutWeight());
            }
            exercises.add(new SharedTemplateExerciseSnapshot(
                    ex.position(),
                    ex.groupPosition(),
                    ex.restSeconds(),
                    includeNotes ? ex.notes() : null,
                    ex.sideMode(),
                    ex.techniqueCode(),
                    ex.exercise(),
                    sets));
        }
        return new SharedTemplateSnapshot(
                raw.sourceTemplateId(),
                raw.name(),
                raw.description(),
                includeNotes ? raw.notes() : null,
                raw.groups(),
                exercises);
    }

    public static SharedRoutineSnapshot sanitizeRoutine(SharedRoutineSnapshot raw,
                                                        boolean includePlannedWeights,
                                                        boolean includeNotes) {
        Objects.requireNonNull(raw, "raw routine is required");
        List<SharedTemplateSnapshot> templates = new ArrayList<>(raw.templates().size());
        for (SharedTemplateSnapshot template : raw.templates()) {
            templates.add(sanitizeTemplate(template, includePlannedWeights, includeNotes));
        }
        return new SharedRoutineSnapshot(
                raw.sourceRoutineId(),
                raw.name(),
                raw.kind(),
                raw.slots(),
                templates);
    }

    public static boolean hasAnyPlannedWeight(SharedTemplateSnapshot template) {
        for (SharedTemplateExerciseSnapshot ex : template.exercises()) {
            for (SharedSetSnapshot set : ex.sets()) {
                if (set.targetWeightGrams() != null && set.targetWeightGrams() != 0L) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean hasAnyNote(SharedTemplateSnapshot template) {
        if (template.notes() != null && !template.notes().trim().isEmpty()) {
            return true;
        }
        for (SharedTemplateExerciseSnapshot ex : template.exercises()) {
            if (ex.notes() != null && !ex.notes().trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
