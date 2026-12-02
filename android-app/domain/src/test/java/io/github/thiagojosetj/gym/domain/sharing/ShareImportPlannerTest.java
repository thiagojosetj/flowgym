package io.github.thiagojosetj.gym.domain.sharing;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;
import io.github.thiagojosetj.gym.domain.template.TemplateOrigin;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ShareImportPlannerTest {

    @Test
    public void plansIndependentCopyReusingCatalogAndDeduplicatingMissingCustomExercises() {
        SharedExerciseSpec catalogBench = new SharedExerciseSpec(
                "barbell_bench_press",
                "Supino reto com barra",
                TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL,
                1,
                Laterality.BILATERAL,
                Collections.singletonList("chest"),
                Collections.emptyList(),
                Collections.singletonList("barbell"),
                null, null, null, null);
        SharedExerciseSpec customFly = new SharedExerciseSpec(
                null,
                "Crucifixo autoral",
                TrackingType.WEIGHT_REPS,
                LoadBasis.PER_IMPLEMENT,
                2,
                Laterality.BILATERAL,
                Collections.singletonList("chest"),
                Collections.emptyList(),
                Collections.singletonList("dumbbell"),
                "Desc", "Inst", null, null);

        SharedTemplateSnapshot snapshot = new SharedTemplateSnapshot(
                "source-tpl-uuid",
                "Peito Completo",
                "Descrição",
                "Notas",
                Collections.singletonList(new SharedGroupSnapshot("A", "SS", 120, 0)),
                Arrays.asList(
                        new SharedTemplateExerciseSnapshot(
                                0, 0, 90, null, SideMode.COMBINED, "PIR", catalogBench,
                                Collections.singletonList(new SharedSetSnapshot(0, 10, 10, null, null, 90, null))),
                        new SharedTemplateExerciseSnapshot(
                                1, 0, 90, null, SideMode.COMBINED, null, customFly,
                                Collections.singletonList(new SharedSetSnapshot(0, 12, 12, null, null, 90, "D"))),
                        new SharedTemplateExerciseSnapshot(
                                2, null, 60, null, SideMode.COMBINED, null, customFly,
                                Collections.singletonList(new SharedSetSnapshot(0, 15, 15, null, null, 60, null)))));

        Set<String> knownCodes = new HashSet<>(Collections.singletonList("barbell_bench_press"));
        ShareImportPlanner.ShareImportPreview preview = ShareImportPlanner.previewTemplate(
                snapshot, knownCodes, false, true);
        assertEquals(ShareKind.WORKOUT_TEMPLATE, preview.kind());
        assertEquals(3, preview.exerciseCount());
        assertEquals(3, preview.setCount());
        assertFalse(preview.includesPlannedWeights());
        assertTrue(preview.includesNotes());
        assertEquals(Collections.singletonList("Crucifixo autoral"), preview.newCustomExerciseNames());

        Map<String, String> catalogIds = new HashMap<>();
        catalogIds.put("barbell_bench_press", "cat-bench-id");
        ShareImportPlanner.ImportPlan plan = ShareImportPlanner.planTemplateImport(
                snapshot, catalogIds, sequentialIds());

        assertEquals(1, plan.newCustomExercises().size());
        String customId = plan.newCustomExercises().get(0).newExerciseId();

        ShareImportPlanner.PlannedTemplate planned = plan.templates().get(0);
        assertNotEquals("source-tpl-uuid", planned.newTemplateId());
        assertEquals(TemplateOrigin.IMPORTED, planned.origin());
        assertEquals("source-tpl-uuid", planned.originTemplateId());
        assertEquals("cat-bench-id", planned.exercises().get(0).resolvedExerciseId());
        assertFalse(planned.exercises().get(0).createdCustomExercise());
        assertEquals(customId, planned.exercises().get(1).resolvedExerciseId());
        assertEquals(customId, planned.exercises().get(2).resolvedExerciseId());
        assertTrue(planned.exercises().get(1).createdCustomExercise());
        assertEquals(Integer.valueOf(0), planned.exercises().get(0).groupPosition());
        assertEquals("PIR", planned.exercises().get(0).techniqueCode());
        assertEquals("D", planned.exercises().get(1).sets().get(0).techniqueCode());
    }

    @Test
    public void plansRoutineImportWithInactiveRoutineAndRemappedSlotTemplateIds() {
        SharedExerciseSpec squat = new SharedExerciseSpec(
                "barbell_back_squat",
                "Agachamento livre",
                TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL,
                1,
                Laterality.BILATERAL,
                Collections.singletonList("quadriceps"),
                Collections.emptyList(),
                Collections.singletonList("barbell"),
                null, null, null, null);
        SharedTemplateSnapshot legTemplate = new SharedTemplateSnapshot(
                "orig-legs",
                "Lower A",
                null,
                null,
                Collections.emptyList(),
                Collections.singletonList(new SharedTemplateExerciseSnapshot(
                        0, null, 120, null, SideMode.COMBINED, null, squat,
                        Collections.singletonList(new SharedSetSnapshot(0, 6, 8, 100_000L, null, 120, null)))));

        SharedRoutineSnapshot routine = new SharedRoutineSnapshot(
                "orig-routine",
                "Ciclo Pernas",
                RoutineKind.CYCLE,
                Arrays.asList(
                        new SharedRoutineSlotSnapshot(0, 0, "Pernas"),
                        new SharedRoutineSlotSnapshot(1, null, "Descanso")),
                Collections.singletonList(legTemplate));

        Set<String> knownCodes = new HashSet<>(Collections.singletonList("barbell_back_squat"));
        ShareImportPlanner.ShareImportPreview preview = ShareImportPlanner.previewRoutine(
                routine, knownCodes, true, false);
        assertEquals(ShareKind.ROUTINE, preview.kind());
        assertEquals(1, preview.templateCount());
        assertEquals(2, preview.routineSlotCount());
        assertEquals(1, preview.routineRestSlotCount());
        assertTrue(preview.includesPlannedWeights());
        assertFalse(preview.includesNotes());

        Map<String, String> catalogIds = Collections.singletonMap("barbell_back_squat", "cat-squat");
        ShareImportPlanner.ImportPlan plan = ShareImportPlanner.planRoutineImport(
                routine, catalogIds, sequentialIds());

        assertEquals(ShareKind.ROUTINE, plan.kind());
        assertFalse(plan.routine().activeOnImport());
        assertNotEquals("orig-routine", plan.routine().newRoutineId());
        String newTemplateId = plan.templates().get(0).newTemplateId();
        assertNotEquals("orig-legs", newTemplateId);
        assertEquals(newTemplateId, plan.routine().slots().get(0).newTemplateId());
        assertNull(plan.routine().slots().get(1).newTemplateId());
    }

    private static IdGenerator sequentialIds() {
        AtomicInteger counter = new AtomicInteger(1);
        return () -> "id-" + counter.getAndIncrement();
    }
}
