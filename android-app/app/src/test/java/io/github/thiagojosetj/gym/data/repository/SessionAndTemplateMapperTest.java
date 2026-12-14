package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.data.local.entity.TemplateSetEntity;
import io.github.thiagojosetj.gym.data.local.entity.WorkoutTemplateEntity;
import io.github.thiagojosetj.gym.data.local.row.ActiveSetRow;
import io.github.thiagojosetj.gym.data.local.row.ExerciseRefRow;
import io.github.thiagojosetj.gym.data.local.row.PreviousSetRow;
import io.github.thiagojosetj.gym.data.local.row.TemplateExerciseRow;
import io.github.thiagojosetj.gym.data.local.row.TemplateGroupRow;
import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SessionGroup;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.domain.template.ExerciseGroup;
import io.github.thiagojosetj.gym.domain.template.SetPlan;
import io.github.thiagojosetj.gym.domain.template.TemplateDraft;

/**
 * Verifies corrupt-row resilience in {@link SessionMapper} and {@link TemplateMapper}: out-of-range
 * weights or broken rep targets stored on disk (for instance after sync/import or clock/schema drift)
 * degrade to {@code null} instead of locking out active sessions, history, or the template editor.
 */
public class SessionAndTemplateMapperTest {

    @Test
    public void sessionMapperReturnsNullWeightInsteadOfCrashingOnOutOfRangeRowsAndPreservesAssistedLoads() {
        ActiveSetRow corruptParent = baseActiveRow("se-1", "set-1", null, 0);
        corruptParent.groupId = "grp-1";
        corruptParent.groupLabel = "A";
        corruptParent.groupRestAfterRoundSeconds = -30;
        corruptParent.groupPosition = -2;
        corruptParent.plannedWeightGrams = -1_000_001L;
        corruptParent.weightGrams = 1_000_001L;
        corruptParent.plannedRepsMin = 8;
        corruptParent.plannedRepsMax = 1000;
        corruptParent.plannedRestSeconds = -15;
        corruptParent.previousSessionExerciseId = "prev-se-1";

        ActiveSetRow corruptSegment = baseActiveRow("se-1", "seg-1", "set-1", 0);
        corruptSegment.weightGrams = 2_000_000L;

        ActiveSetRow assistedSet = baseActiveRow("se-2", "set-2", null, 0);
        assistedSet.exercisePosition = 1;
        assistedSet.plannedWeightGrams = -20_000L;
        assistedSet.weightGrams = -15_000L;
        assistedSet.plannedRepsMin = 8;
        assistedSet.plannedRepsMax = 10;
        assistedSet.plannedRestSeconds = 90;

        PreviousSetRow corruptPrevious = new PreviousSetRow();
        corruptPrevious.sessionExerciseId = "prev-se-1";
        corruptPrevious.position = 0;
        corruptPrevious.status = SetStatus.COMPLETED;
        corruptPrevious.weightGrams = 1_500_000L;
        corruptPrevious.reps = 10;

        List<ActiveSetRow> rows = Arrays.asList(corruptParent, corruptSegment, assistedSet);
        List<SessionExercise> exercises = SessionMapper.toExercises(rows,
                Collections.singletonList(corruptPrevious));
        Map<String, SessionGroup> groups = SessionMapper.toGroups(rows);

        assertEquals(2, exercises.size());
        LoggedSet mappedCorrupt = exercises.get(0).sets().get(0);
        assertNull(mappedCorrupt.plannedWeight());
        assertNull(mappedCorrupt.values().weight());
        assertNull(mappedCorrupt.plannedReps());
        assertEquals(0, mappedCorrupt.plannedRestSeconds());
        assertNotNull(mappedCorrupt.previous());
        assertNull(mappedCorrupt.previous().weight());
        assertEquals(Integer.valueOf(10), mappedCorrupt.previous().reps());
        assertEquals(1, mappedCorrupt.segments().size());
        assertNull(mappedCorrupt.segments().get(0).values().weight());

        LoggedSet mappedAssisted = exercises.get(1).sets().get(0);
        assertNotNull(mappedAssisted.plannedWeight());
        assertEquals(-20_000L, mappedAssisted.plannedWeight().grams());
        assertNotNull(mappedAssisted.values().weight());
        assertEquals(-15_000L, mappedAssisted.values().weight().grams());
        assertEquals(RepRange.between(8, 10), mappedAssisted.plannedReps());
        assertEquals(90, mappedAssisted.plannedRestSeconds());

        SessionGroup group = groups.get("se-1");
        assertNotNull(group);
        assertEquals(0, group.restAfterRoundSeconds());
        assertEquals(0, group.position());
    }

    @Test
    public void templateMapperHandlesCorruptWeightsAndRepRangesWithoutCrashingAndSupportsMaxOnlyReps() {
        WorkoutTemplateEntity root = new WorkoutTemplateEntity();
        root.id = "tpl-1";
        root.name = "Treino A";

        TemplateExerciseRow exRow = new TemplateExerciseRow();
        exRow.id = "te-1";
        exRow.position = 0;
        exRow.restSeconds = 90;
        exRow.sideMode = SideMode.COMBINED;
        exRow.exercise = new ExerciseRefRow();
        exRow.exercise.id = "ex-1";
        exRow.exercise.name = "Barra fixa";
        exRow.exercise.trackingType = TrackingType.BODYWEIGHT_REPS;
        exRow.exercise.loadBasis = LoadBasis.TOTAL;
        exRow.exercise.implementCount = 1;
        exRow.exercise.laterality = Laterality.BILATERAL;

        TemplateSetEntity overWeightAndInvertedReps = templateSet("ts-1", "te-1", 0, 12, 8, 1_000_001L);
        TemplateSetEntity underWeightAndZeroMin = templateSet("ts-2", "te-1", 1, 0, 10, -1_000_001L);
        TemplateSetEntity assistedAndMaxOnly = templateSet("ts-3", "te-1", 2, null, 10, -15_000L);
        TemplateSetEntity overMaxReps = templateSet("ts-4", "te-1", 3, 8, 1000, null);
        TemplateSetEntity validSet = templateSet("ts-5", "te-1", 4, 8, 12, 80_000L);

        TemplateDraft draft = TemplateMapper.toDraft(
                root,
                Collections.singletonList(exRow),
                Arrays.asList(overWeightAndInvertedReps, underWeightAndZeroMin,
                        assistedAndMaxOnly, overMaxReps, validSet),
                () -> "unused-id");

        List<SetPlan> sets = draft.exercises().get(0).sets();
        assertEquals(5, sets.size());

        assertNull(sets.get(0).weight());
        assertNull(sets.get(0).reps());

        assertNull(sets.get(1).weight());
        assertNull(sets.get(1).reps());

        assertNotNull(sets.get(2).weight());
        assertEquals(-15_000L, sets.get(2).weight().grams());
        assertEquals(RepRange.exactly(10), sets.get(2).reps());

        assertNull(sets.get(3).reps());

        assertNotNull(sets.get(4).weight());
        assertEquals(80_000L, sets.get(4).weight().grams());
        assertEquals(RepRange.between(8, 12), sets.get(4).reps());

        TemplateGroupRow groupRow = new TemplateGroupRow();
        groupRow.id = "tg-1";
        groupRow.label = "A";
        groupRow.restAfterRoundSeconds = -45;
        groupRow.position = -1;

        ExerciseGroup group = TemplateMapper.toGroup(groupRow);
        assertEquals(0, group.restAfterRoundSeconds());
        assertEquals(0, group.position());
    }

    private static ActiveSetRow baseActiveRow(String sessionExerciseId, String setId,
                                            String parentSetId, int setPosition) {
        ActiveSetRow row = new ActiveSetRow();
        row.sessionExerciseId = sessionExerciseId;
        row.exerciseId = "ex-1";
        row.exerciseName = "Barra fixa";
        row.implementCount = 1;
        row.exerciseRestSeconds = 90;
        row.setId = setId;
        row.parentSetId = parentSetId;
        row.setPosition = setPosition;
        row.status = SetStatus.PENDING;
        return row;
    }

    private static TemplateSetEntity templateSet(String id, String templateExerciseId, int position,
                                                 Integer minReps, Integer maxReps, Long weightGrams) {
        TemplateSetEntity entity = new TemplateSetEntity();
        entity.id = id;
        entity.templateExerciseId = templateExerciseId;
        entity.position = position;
        entity.targetRepsMin = minReps;
        entity.targetRepsMax = maxReps;
        entity.targetWeightGrams = weightGrams;
        return entity;
    }
}
