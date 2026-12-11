package io.github.thiagojosetj.gym.domain.sharing;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.routine.RoutineKind;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ShareSanitizerTest {

    @Test
    public void stripsPlannedWeightsAndNotesWhenFlagsAreFalse() {
        SharedTemplateSnapshot raw = sampleTemplate(60_000L, "Nota treino", "Nota exercicio");

        SharedTemplateSnapshot sanitized = ShareSanitizer.sanitizeTemplate(raw, false, false);

        assertNull(sanitized.notes());
        assertNull(sanitized.exercises().get(0).notes());
        assertNull(sanitized.exercises().get(0).sets().get(0).targetWeightGrams());
        assertFalse(ShareSanitizer.hasAnyPlannedWeight(sanitized));
        assertFalse(ShareSanitizer.hasAnyNote(sanitized));
        // Structural fields remain intact
        assertEquals("Push A", sanitized.name());
        assertEquals(Integer.valueOf(8), sanitized.exercises().get(0).sets().get(0).targetRepsMin());
        assertEquals(Integer.valueOf(10), sanitized.exercises().get(0).sets().get(0).targetRepsMax());
    }

    @Test
    public void preservesPlannedWeightsAndNotesWhenExplicitlyOptedIn() {
        SharedTemplateSnapshot raw = sampleTemplate(60_000L, "Nota treino", "Nota exercicio");

        SharedTemplateSnapshot weightsOnly = ShareSanitizer.sanitizeTemplate(raw, true, false);
        assertEquals(Long.valueOf(60_000L), weightsOnly.exercises().get(0).sets().get(0).targetWeightGrams());
        assertNull(weightsOnly.notes());
        assertNull(weightsOnly.exercises().get(0).notes());
        assertTrue(ShareSanitizer.hasAnyPlannedWeight(weightsOnly));
        assertFalse(ShareSanitizer.hasAnyNote(weightsOnly));

        SharedTemplateSnapshot both = ShareSanitizer.sanitizeTemplate(raw, true, true);
        assertEquals("Nota treino", both.notes());
        assertEquals("Nota exercicio", both.exercises().get(0).notes());
        assertEquals(Long.valueOf(60_000L), both.exercises().get(0).sets().get(0).targetWeightGrams());
        assertTrue(ShareSanitizer.hasAnyNote(both));
    }

    @Test
    public void sanitizesAllTemplatesInsideSharedRoutineAndNormalizesBodyweightLoadSemantics() {
        SharedExerciseSpec pushUp = new SharedExerciseSpec(
                null,
                "Flexão",
                TrackingType.BODYWEIGHT_REPS,
                LoadBasis.PER_IMPLEMENT,
                2,
                Laterality.BILATERAL,
                Collections.singletonList("chest"),
                Collections.emptyList(),
                Collections.emptyList(),
                null, null, null, null);
        // Bodyweight exercises must normalize loadBasis to TOTAL x 1 (LIB-06)
        assertEquals(LoadBasis.TOTAL, pushUp.loadBasis());
        assertEquals(1, pushUp.implementCount());

        SharedRoutineSnapshot routine = new SharedRoutineSnapshot(
                "r-1",
                "Upper/Lower",
                RoutineKind.CYCLE,
                Arrays.asList(
                        new SharedRoutineSlotSnapshot(0, 0, "Dia A"),
                        new SharedRoutineSlotSnapshot(1, null, "Descanso")),
                Collections.singletonList(sampleTemplate(40_000L, "Observação secreta", "Banco 3")));

        SharedRoutineSnapshot clean = ShareSanitizer.sanitizeRoutine(routine, false, false);
        assertNull(clean.templates().get(0).notes());
        assertNull(clean.templates().get(0).exercises().get(0).notes());
        assertNull(clean.templates().get(0).exercises().get(0).sets().get(0).targetWeightGrams());
    }

    @Test
    public void detectsAndStripsNegativeAssistancePlannedWeightsHonestly() {
        SharedTemplateSnapshot assisted = sampleTemplate(-20_000L, null, null);
        assertTrue(ShareSanitizer.hasAnyPlannedWeight(assisted));

        SharedTemplateSnapshot kept = ShareSanitizer.sanitizeTemplate(assisted, true, false);
        assertEquals(Long.valueOf(-20_000L), kept.exercises().get(0).sets().get(0).targetWeightGrams());
        assertTrue(ShareSanitizer.hasAnyPlannedWeight(kept));

        SharedTemplateSnapshot stripped = ShareSanitizer.sanitizeTemplate(assisted, false, false);
        assertNull(stripped.exercises().get(0).sets().get(0).targetWeightGrams());
        assertFalse(ShareSanitizer.hasAnyPlannedWeight(stripped));
    }

    private static SharedTemplateSnapshot sampleTemplate(Long weightG, String tplNote, String exNote) {
        SharedExerciseSpec bench = new SharedExerciseSpec(
                "barbell_bench_press",
                "Supino reto com barra",
                TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL,
                1,
                Laterality.BILATERAL,
                Collections.singletonList("chest"),
                Collections.singletonList("triceps"),
                Collections.singletonList("barbell"),
                null, null, null, null);
        SharedSetSnapshot set = new SharedSetSnapshot(0, 8, 10, weightG, null, 90, null);
        SharedTemplateExerciseSnapshot ex = new SharedTemplateExerciseSnapshot(
                0, null, 90, exNote, SideMode.COMBINED, null, bench, Collections.singletonList(set));
        return new SharedTemplateSnapshot(
                "tpl-1",
                "Push A",
                "Peito e tríceps",
                tplNote,
                Collections.emptyList(),
                Collections.singletonList(ex));
    }
}
