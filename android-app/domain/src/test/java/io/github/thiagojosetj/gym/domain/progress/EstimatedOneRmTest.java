package io.github.thiagojosetj.gym.domain.progress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.domain.session.SetValues;

/**
 * Tests Epley 1RM estimation rules (PRODUCT_SPEC §10 / §18 Q6).
 */
public class EstimatedOneRmTest {

    @Test
    public void epleyFormulaCalculatesWithinTenRepsAndRefusesElevenOrMore() {
        assertEquals(Long.valueOf(80_000L), EstimatedOneRm.estimateGrams(80_000L, 1));
        assertEquals(Long.valueOf(101_333L), EstimatedOneRm.estimateGrams(80_000L, 8));
        assertEquals(Long.valueOf(100_000L), EstimatedOneRm.estimateGrams(75_000L, 10));
        // 80 kg x 5 -> 80 * (1 + 5/30) = 93.333 kg -> 93_333 g
        assertEquals(Long.valueOf(93_333L), EstimatedOneRm.estimateGrams(80_000L, 5));
        // 10 reps is allowed; 11 reps diverges too much and returns null.
        assertEquals(Long.valueOf(133_333L), EstimatedOneRm.estimateGrams(100_000L, 10));
        assertNull(EstimatedOneRm.estimateGrams(100_000L, 11));
        assertNull(EstimatedOneRm.estimateGrams(0L, 5));
        assertNull(EstimatedOneRm.estimateGrams(-5_000L, 5));
    }

    @Test
    public void bestOfIgnoresWarmupsBodyweightAndHighRepSetsPreservesPerImplement() {
        LoggedSet warmup = set("w", true, 120d, 3);
        LoggedSet highReps = set("hi", false, 80d, 12); // >10 reps must be ignored
        LoggedSet heavyBar = set("ok", false, 90d, 5); // 90 * (1 + 5/30) = 105_000 g

        ExerciseAppearance barbellSession = appearance("s1", "2026-09-21", 100L,
                LoadBasis.TOTAL, Arrays.asList(warmup, highReps, heavyBar));
        EstimatedOneRm.Best best = EstimatedOneRm.bestOf(Collections.singletonList(barbellSession));
        assertNotNull(best);
        assertEquals(105_000L, best.estimatedGrams());
        assertEquals(90_000L, best.sourceWeightGrams());
        assertEquals(5, best.sourceReps());
        assertFalse(best.loadPerImplement());

        // Ties preserve the earliest session.
        ExerciseAppearance tieSession = appearance("s2", "2026-09-28", 200L,
                LoadBasis.TOTAL, Collections.singletonList(set("tie", false, 90d, 5)));
        EstimatedOneRm.Best tied = EstimatedOneRm.bestOf(Arrays.asList(barbellSession, tieSession));
        assertEquals("s1", tied.sessionId());

        // Dumbbells preserve loadPerImplement = true.
        ExerciseAppearance dumbbellSession = appearance("s3", "2026-10-05", 300L,
                LoadBasis.PER_IMPLEMENT, Collections.singletonList(set("db", false, 30d, 10)));
        EstimatedOneRm.Best dbBest = EstimatedOneRm.bestOf(Collections.singletonList(dumbbellSession));
        assertTrue(dbBest.loadPerImplement());
        assertEquals(40_000L, dbBest.estimatedGrams());

        // High-rep-only exercise returns null rather than an estimate.
        ExerciseAppearance highRepOnly = appearance("s4", "2026-10-06", 400L,
                LoadBasis.TOTAL, Collections.singletonList(highReps));
        assertNull(EstimatedOneRm.bestOf(Collections.singletonList(highRepOnly)));
    }

    @Test
    public void unilateralPerSideUsesSingleSideRepsNotDoubledTotal() {
        LoggedSet perSide = new LoggedSet("p1", 0, 1, null, null, true,
                null, null, null, 90,
                new SetValues(Weight.of(20d, WeightUnit.KILOGRAM), null, 10, 9, null),
                SetStatus.COMPLETED, 1L, null, null, Collections.emptyList());
        SessionExercise ex = new SessionExercise("se1", "ex1", 0, "Rosca unilateral",
                TrackingType.WEIGHT_REPS, LoadBasis.PER_IMPLEMENT, 1, Laterality.UNILATERAL,
                SideMode.PER_SIDE, 90, null, null, "dumbbell",
                Collections.singletonList(perSide));
        ExerciseAppearance app = new ExerciseAppearance("s1", "2026-09-21", 100L, ex);

        // min(10, 9) = 9 reps <= 10 (NOT 19 combined!): 20 * (1 + 9/30) = 26_000 g.
        EstimatedOneRm.Best best = EstimatedOneRm.bestOf(Collections.singletonList(app));
        assertNotNull(best);
        assertEquals(9, best.sourceReps());
        assertEquals(26_000L, best.estimatedGrams());
    }

    private static ExerciseAppearance appearance(String sessionId, String date, long startedAt,
                                                 LoadBasis basis, java.util.List<LoggedSet> sets) {
        SessionExercise ex = new SessionExercise("se-" + sessionId, "ex-1", 0, "Supino",
                TrackingType.WEIGHT_REPS, basis, basis == LoadBasis.PER_IMPLEMENT ? 2 : 1,
                Laterality.BILATERAL, SideMode.COMBINED, 90, null, null, "barbell", sets);
        return new ExerciseAppearance(sessionId, date, startedAt, ex);
    }

    private static LoggedSet set(String id, boolean warmUp, double kg, int reps) {
        return new LoggedSet(id, 0, warmUp ? null : 1, warmUp ? "t-aq" : null,
                warmUp ? "AQ" : null, !warmUp, null, null, null, 90,
                new SetValues(Weight.of(kg, WeightUnit.KILOGRAM), reps, null, null, null),
                SetStatus.COMPLETED, 1L, null, null, Collections.emptyList());
    }
}
