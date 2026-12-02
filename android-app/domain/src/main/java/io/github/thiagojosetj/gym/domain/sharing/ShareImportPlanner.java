package io.github.thiagojosetj.gym.domain.sharing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.domain.template.TemplateRules;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/**
 * Pure non-destructive import planner (PRODUCT_SPEC §14, ADR-0047).
 *
 * <p>Every imported workout or routine receives fresh client UUIDs, {@link TemplateOrigin#IMPORTED},
 * and {@code originTemplateId} pointing to the shared source template (for provenance only).
 * Catalog exercises matched by {@code catalogCode} are reused; missing or custom exercises are
 * deduplicated and planned as new local custom exercises so nothing is dropped silently.
 *
 * <p>Compatible with Android API 28+ without core library desugaring.
 */
public final class ShareImportPlanner {

    public record NewCustomExercisePlan(
            String newExerciseId,
            SharedExerciseSpec spec) {
    }

    public record PlannedExercise(
            String newTemplateExerciseId,
            String resolvedExerciseId,
            boolean createdCustomExercise,
            Integer groupPosition,
            int position,
            int restSeconds,
            String notes,
            io.github.thiagojosetj.gym.domain.model.SideMode sideMode,
            String techniqueCode,
            List<PlannedSet> sets) {
    }

    public record PlannedSet(
            String newSetId,
            int position,
            Integer targetRepsMin,
            Integer targetRepsMax,
            Long targetWeightGrams,
            Integer targetDurationSeconds,
            Integer restSeconds,
            String techniqueCode) {
    }

    public record PlannedGroup(
            String newGroupId,
            String label,
            String techniqueCode,
            int restAfterRoundSeconds,
            int position) {
    }

    public record PlannedTemplate(
            String newTemplateId,
            TemplateOrigin origin,
            String originTemplateId,
            String name,
            String description,
            String notes,
            List<PlannedGroup> groups,
            List<PlannedExercise> exercises) {
    }

    public record PlannedRoutineSlot(
            String newSlotId,
            int dayIndex,
            String newTemplateId,
            String label) {
    }

    public record PlannedRoutine(
            String newRoutineId,
            String name,
            io.github.thiagojosetj.gym.domain.routine.RoutineKind kind,
            boolean activeOnImport,
            List<PlannedRoutineSlot> slots) {
    }

    public record ImportPlan(
            ShareKind kind,
            List<NewCustomExercisePlan> newCustomExercises,
            List<PlannedTemplate> templates,
            PlannedRoutine routine) {
    }

    public record ShareImportPreview(
            ShareKind kind,
            String title,
            int templateCount,
            int exerciseCount,
            int setCount,
            int routineSlotCount,
            int routineRestSlotCount,
            boolean includesPlannedWeights,
            boolean includesNotes,
            List<String> newCustomExerciseNames) {
    }

    private ShareImportPlanner() {
    }

    /** Computes an honest summary of what importing this template would create locally. */
    public static ShareImportPreview previewTemplate(SharedTemplateSnapshot template,
                                                     Set<String> knownCatalogCodes,
                                                     boolean includesPlannedWeights,
                                                     boolean includesNotes) {
        Objects.requireNonNull(template, "template is required");
        Objects.requireNonNull(knownCatalogCodes, "knownCatalogCodes is required");
        List<String> newCustom = collectMissingCustomNames(Collections.singletonList(template), knownCatalogCodes);
        return new ShareImportPreview(
                ShareKind.WORKOUT_TEMPLATE,
                template.name(),
                1,
                template.exercises().size(),
                template.totalSetCount(),
                0,
                0,
                includesPlannedWeights || ShareSanitizer.hasAnyPlannedWeight(template),
                includesNotes || ShareSanitizer.hasAnyNote(template),
                newCustom);
    }

    /** Computes an honest summary of what importing this routine would create locally. */
    public static ShareImportPreview previewRoutine(SharedRoutineSnapshot routine,
                                                    Set<String> knownCatalogCodes,
                                                    boolean includesPlannedWeights,
                                                    boolean includesNotes) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(knownCatalogCodes, "knownCatalogCodes is required");
        int exercises = 0;
        int sets = 0;
        boolean anyWeight = includesPlannedWeights;
        boolean anyNote = includesNotes;
        for (SharedTemplateSnapshot template : routine.templates()) {
            exercises += template.exercises().size();
            sets += template.totalSetCount();
            if (!anyWeight && ShareSanitizer.hasAnyPlannedWeight(template)) {
                anyWeight = true;
            }
            if (!anyNote && ShareSanitizer.hasAnyNote(template)) {
                anyNote = true;
            }
        }
        int restSlots = 0;
        for (SharedRoutineSlotSnapshot slot : routine.slots()) {
            if (slot.isRest()) {
                restSlots++;
            }
        }
        List<String> newCustom = collectMissingCustomNames(routine.templates(), knownCatalogCodes);
        return new ShareImportPreview(
                ShareKind.ROUTINE,
                routine.name(),
                routine.templates().size(),
                exercises,
                sets,
                routine.slots().size(),
                restSlots,
                anyWeight,
                anyNote,
                newCustom);
    }

    /** Plans a non-destructive copy import of a shared template. */
    public static ImportPlan planTemplateImport(SharedTemplateSnapshot template,
                                                  Map<String, String> catalogCodeToExerciseId,
                                                  IdGenerator ids) {
        Objects.requireNonNull(template, "template is required");
        Objects.requireNonNull(catalogCodeToExerciseId, "catalogCodeToExerciseId is required");
        Objects.requireNonNull(ids, "ids is required");
        Map<String, NewCustomExercisePlan> customByKey = new LinkedHashMap<>();
        PlannedTemplate planned = planSingleTemplate(template, catalogCodeToExerciseId, customByKey, ids);
        return new ImportPlan(
                ShareKind.WORKOUT_TEMPLATE,
                Collections.unmodifiableList(new ArrayList<>(customByKey.values())),
                Collections.singletonList(planned),
                null);
    }

    /** Plans a non-destructive copy import of a shared routine and all its templates (inactive by default). */
    public static ImportPlan planRoutineImport(SharedRoutineSnapshot routine,
                                                 Map<String, String> catalogCodeToExerciseId,
                                                 IdGenerator ids) {
        Objects.requireNonNull(routine, "routine is required");
        Objects.requireNonNull(catalogCodeToExerciseId, "catalogCodeToExerciseId is required");
        Objects.requireNonNull(ids, "ids is required");
        Map<String, NewCustomExercisePlan> customByKey = new LinkedHashMap<>();
        List<PlannedTemplate> plannedTemplates = new ArrayList<>(routine.templates().size());
        for (SharedTemplateSnapshot template : routine.templates()) {
            plannedTemplates.add(planSingleTemplate(template, catalogCodeToExerciseId, customByKey, ids));
        }
        List<PlannedRoutineSlot> plannedSlots = new ArrayList<>(routine.slots().size());
        for (SharedRoutineSlotSnapshot slot : routine.slots()) {
            String mappedTemplateId = slot.templateIndex() == null
                    ? null
                    : plannedTemplates.get(slot.templateIndex()).newTemplateId();
            plannedSlots.add(new PlannedRoutineSlot(
                    ids.newId(),
                    slot.dayIndex(),
                    mappedTemplateId,
                    slot.label()));
        }
        PlannedRoutine plannedRoutine = new PlannedRoutine(
                ids.newId(),
                routine.name(),
                routine.kind(),
                false,
                Collections.unmodifiableList(plannedSlots));
        return new ImportPlan(
                ShareKind.ROUTINE,
                Collections.unmodifiableList(new ArrayList<>(customByKey.values())),
                Collections.unmodifiableList(plannedTemplates),
                plannedRoutine);
    }

    private static PlannedTemplate planSingleTemplate(SharedTemplateSnapshot template,
                                                      Map<String, String> catalogCodeToExerciseId,
                                                      Map<String, NewCustomExercisePlan> customByKey,
                                                      IdGenerator ids) {
        List<PlannedGroup> groups = new ArrayList<>(template.groups().size());
        for (SharedGroupSnapshot group : template.groups()) {
            groups.add(new PlannedGroup(
                    ids.newId(),
                    group.label(),
                    group.techniqueCode(),
                    group.restAfterRoundSeconds(),
                    group.position()));
        }
        List<PlannedExercise> exercises = new ArrayList<>(template.exercises().size());
        for (SharedTemplateExerciseSnapshot ex : template.exercises()) {
            SharedExerciseSpec spec = ex.exercise();
            String resolvedId = spec.catalogCode() != null
                    ? catalogCodeToExerciseId.get(spec.catalogCode())
                    : null;
            boolean createdCustom = false;
            if (resolvedId == null) {
                createdCustom = true;
                String key = spec.logicalKey();
                NewCustomExercisePlan customPlan = customByKey.get(key);
                if (customPlan == null) {
                    customPlan = new NewCustomExercisePlan(ids.newId(), spec);
                    customByKey.put(key, customPlan);
                }
                resolvedId = customPlan.newExerciseId();
            }
            List<PlannedSet> sets = new ArrayList<>(ex.sets().size());
            for (SharedSetSnapshot s : ex.sets()) {
                sets.add(new PlannedSet(
                        ids.newId(),
                        s.position(),
                        s.targetRepsMin(),
                        s.targetRepsMax(),
                        s.targetWeightGrams(),
                        s.targetDurationSeconds(),
                        s.restSeconds(),
                        s.techniqueCode()));
            }
            Integer validGroupPos = ex.groupPosition() != null
                    && ex.groupPosition() >= 0
                    && ex.groupPosition() < groups.size()
                    ? ex.groupPosition()
                    : null;
            exercises.add(new PlannedExercise(
                    ids.newId(),
                    resolvedId,
                    createdCustom,
                    validGroupPos,
                    ex.position(),
                    ex.restSeconds(),
                    ex.notes(),
                    ex.sideMode(),
                    ex.techniqueCode(),
                    Collections.unmodifiableList(sets)));
        }
        return new PlannedTemplate(
                ids.newId(),
                TemplateOrigin.IMPORTED,
                template.sourceTemplateId(),
                clampTemplateName(template.name()),
                template.description(),
                template.notes(),
                Collections.unmodifiableList(groups),
                Collections.unmodifiableList(exercises));
    }

    private static List<String> collectMissingCustomNames(List<SharedTemplateSnapshot> templates,
                                                          Set<String> knownCatalogCodes) {
        Map<String, String> seen = new LinkedHashMap<>();
        for (SharedTemplateSnapshot template : templates) {
            for (SharedTemplateExerciseSnapshot ex : template.exercises()) {
                SharedExerciseSpec spec = ex.exercise();
                if (spec.catalogCode() != null && knownCatalogCodes.contains(spec.catalogCode())) {
                    continue;
                }
                String key = spec.logicalKey();
                if (!seen.containsKey(key)) {
                    seen.put(key, spec.name());
                }
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(seen.values()));
    }

    private static String clampTemplateName(String name) {
        String trimmed = name.trim();
        if (trimmed.length() <= TemplateRules.MAX_NAME_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, TemplateRules.MAX_NAME_LENGTH).trim();
    }
}
