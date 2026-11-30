package io.github.thiagojosetj.gym.domain.library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

public class CustomExerciseDraftTest {

    private static IdGenerator seqIds() {
        AtomicInteger next = new AtomicInteger(1);
        return () -> "ex-" + next.getAndIncrement();
    }

    @Test
    public void newDraftRequiresNameAndAtLeastOnePrimaryMuscle() {
        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(seqIds());

        List<CustomExerciseDraft.Error> errors = draft.validate();
        assertTrue(errors.contains(CustomExerciseDraft.Error.NAME_BLANK));
        assertTrue(errors.contains(CustomExerciseDraft.Error.NO_PRIMARY_MUSCLE));
        assertFalse(draft.isModified());
    }

    @Test
    public void validDraftHasNoErrorsAndNormalizesSearchTextWithAliases() {
        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(seqIds());
        draft.rename("  Rosca Zottman com Halteres  ");
        draft.setAliases("Zottman curl, Bíceps giratório");
        draft.setPrimaryMuscles(Collections.singletonList("biceps"));

        assertEquals(Collections.emptyList(), draft.validate());
        assertEquals("Rosca Zottman com Halteres", draft.name());
        assertEquals("rosca zottman com halteres zottman curl biceps giratorio", draft.searchText());
        assertTrue(draft.isModified());
    }

    @Test
    public void blankOptionalFieldsBecomeNull() {
        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(seqIds());
        draft.rename("Meu exercício");
        draft.setPrimaryMuscles(Collections.singletonList("chest"));
        draft.setAliases("   ");
        draft.setDescription("\n ");
        draft.setInstructions(" ");
        draft.setTips("  ");
        draft.setCommonMistakes("");
        draft.setNotes("   ");

        assertNull(draft.aliases());
        assertNull(draft.description());
        assertNull(draft.instructions());
        assertNull(draft.tips());
        assertNull(draft.commonMistakes());
        assertNull(draft.notes());
    }

    @Test
    public void primaryAndSecondaryMusclesAreNeverTheSameMuscle() {
        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(seqIds());
        draft.setPrimaryMuscles(Arrays.asList("chest", "chest", "triceps"));
        draft.setSecondaryMuscles(Arrays.asList("chest", "shoulders", "shoulders"));

        assertEquals(Arrays.asList("chest", "triceps"), draft.primaryMuscleIds());
        assertEquals(Collections.singletonList("shoulders"), draft.secondaryMuscleIds());

        // Moving shoulders into primary removes it from secondary automatically.
        draft.setPrimaryMuscles(Arrays.asList("chest", "shoulders"));
        assertEquals(Collections.emptyList(), draft.secondaryMuscleIds());
    }

    @Test
    public void nonWeightedTrackingTypesForceTotalLoadAndOneImplement() {
        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(seqIds());
        draft.setLoadBasis(LoadBasis.PER_IMPLEMENT);
        assertEquals(LoadBasis.PER_IMPLEMENT, draft.effectiveLoadBasis());
        assertEquals(2, draft.effectiveImplementCount());

        draft.setTrackingType(TrackingType.BODYWEIGHT_REPS);
        assertFalse(draft.supportsLoadBasis());
        assertEquals(LoadBasis.TOTAL, draft.effectiveLoadBasis());
        assertEquals(1, draft.effectiveImplementCount());

        // Trying to set PER_IMPLEMENT while BODYWEIGHT_REPS is ignored.
        draft.setLoadBasis(LoadBasis.PER_IMPLEMENT);
        assertEquals(LoadBasis.TOTAL, draft.effectiveLoadBasis());
        assertEquals(1, draft.effectiveImplementCount());

        draft.setTrackingType(TrackingType.DURATION);
        assertFalse(draft.supportsLoadBasis());
        assertEquals(LoadBasis.TOTAL, draft.effectiveLoadBasis());

        draft.setTrackingType(TrackingType.REPS_ONLY);
        assertFalse(draft.supportsLoadBasis());
        assertEquals(LoadBasis.TOTAL, draft.effectiveLoadBasis());

        draft.setTrackingType(TrackingType.WEIGHT_DURATION);
        assertTrue(draft.supportsLoadBasis());
        // Switching away from weighted and back must not resurrect an old PER_IMPLEMENT setting.
        assertEquals(LoadBasis.TOTAL, draft.effectiveLoadBasis());
        assertEquals(1, draft.effectiveImplementCount());
    }

    @Test
    public void switchingToPerImplementDefaultsImplementCountFromLaterality() {
        CustomExerciseDraft bilateral = CustomExerciseDraft.newExercise(seqIds());
        bilateral.setLaterality(Laterality.BILATERAL);
        bilateral.setLoadBasis(LoadBasis.PER_IMPLEMENT);
        assertEquals(2, bilateral.effectiveImplementCount());

        CustomExerciseDraft unilateral = CustomExerciseDraft.newExercise(seqIds());
        unilateral.setLaterality(Laterality.UNILATERAL);
        unilateral.setLoadBasis(LoadBasis.PER_IMPLEMENT);
        assertEquals(1, unilateral.effectiveImplementCount());

        unilateral.setImplementCount(2);
        assertEquals(2, unilateral.effectiveImplementCount());
        unilateral.setImplementCount(3);
        assertTrue(unilateral.validate().contains(CustomExerciseDraft.Error.INVALID_IMPLEMENT_COUNT));
    }

    @Test
    public void enforcesLengthAndCollectionSizeLimits() {
        CustomExerciseDraft draft = CustomExerciseDraft.newExercise(seqIds());
        draft.rename(repeat('a', ExerciseRules.MAX_NAME_LENGTH + 1));
        draft.setAliases(repeat('b', ExerciseRules.MAX_ALIASES_LENGTH + 1));
        draft.setDescription(repeat('c', ExerciseRules.MAX_DESCRIPTION_LENGTH + 1));
        draft.setInstructions(repeat('d', ExerciseRules.MAX_INSTRUCTIONS_LENGTH + 1));
        draft.setTips(repeat('e', ExerciseRules.MAX_TIPS_LENGTH + 1));
        draft.setCommonMistakes(repeat('f', ExerciseRules.MAX_COMMON_MISTAKES_LENGTH + 1));
        draft.setNotes(repeat('g', ExerciseRules.MAX_NOTES_LENGTH + 1));
        draft.setPrimaryMuscles(ids("p", ExerciseRules.MAX_PRIMARY_MUSCLES + 1));
        draft.setSecondaryMuscles(ids("s", ExerciseRules.MAX_SECONDARY_MUSCLES + 1));
        draft.setEquipment(ids("eq", ExerciseRules.MAX_EQUIPMENT + 1));

        List<CustomExerciseDraft.Error> errors = draft.validate();
        assertTrue(errors.contains(CustomExerciseDraft.Error.NAME_TOO_LONG));
        assertTrue(errors.contains(CustomExerciseDraft.Error.ALIASES_TOO_LONG));
        assertTrue(errors.contains(CustomExerciseDraft.Error.DESCRIPTION_TOO_LONG));
        assertTrue(errors.contains(CustomExerciseDraft.Error.INSTRUCTIONS_TOO_LONG));
        assertTrue(errors.contains(CustomExerciseDraft.Error.TIPS_TOO_LONG));
        assertTrue(errors.contains(CustomExerciseDraft.Error.COMMON_MISTAKES_TOO_LONG));
        assertTrue(errors.contains(CustomExerciseDraft.Error.NOTES_TOO_LONG));
        assertTrue(errors.contains(CustomExerciseDraft.Error.TOO_MANY_PRIMARY_MUSCLES));
        assertTrue(errors.contains(CustomExerciseDraft.Error.TOO_MANY_SECONDARY_MUSCLES));
        assertTrue(errors.contains(CustomExerciseDraft.Error.TOO_MANY_EQUIPMENT));
    }

    @Test
    public void existingDraftStartsUnmodifiedAndMarksSaved() {
        CustomExerciseDraft draft = CustomExerciseDraft.existing(
                "ex-1", "Remada baixa", "pulley", null, null, null, null, null,
                TrackingType.WEIGHT_REPS, LoadBasis.TOTAL, 1, Laterality.BILATERAL,
                Collections.singletonList("back.lats"),
                Collections.singletonList("biceps"),
                Collections.singletonList("cable"));

        assertFalse(draft.isNew());
        assertFalse(draft.isModified());
        assertEquals(Collections.emptyList(), draft.validate());

        draft.rename("Remada baixa no triângulo");
        assertTrue(draft.isModified());
        draft.markSaved();
        assertFalse(draft.isModified());
    }

    @Test
    public void existingDraftRemovesPrimaryOverlapFromSecondaryMuscles() {
        CustomExerciseDraft draft = CustomExerciseDraft.existing(
                "ex-2", "Supino", null, null, null, null, null, null,
                TrackingType.WEIGHT_REPS, LoadBasis.TOTAL, 1, Laterality.BILATERAL,
                Arrays.asList("chest", "chest", "triceps"),
                Arrays.asList("chest", "shoulders", "triceps", "shoulders"),
                Collections.singletonList("barbell"));

        assertEquals(Arrays.asList("chest", "triceps"), draft.primaryMuscleIds());
        assertEquals(Collections.singletonList("shoulders"), draft.secondaryMuscleIds());
    }

    private static String repeat(char ch, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(ch);
        }
        return sb.toString();
    }

    private static List<String> ids(String prefix, int count) {
        List<String> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(prefix + "-" + i);
        }
        return list;
    }
}
