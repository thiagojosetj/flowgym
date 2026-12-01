package io.github.thiagojosetj.gym.domain.achievement;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure domain tests for Phase 7 achievements: progressive tiers, all 7 rule types, boundary
 * conditions, per-exercise strength thresholds, and non-revocation (PRODUCT_SPEC §13 & §18 Q5).
 */
public class AchievementEvaluatorTest {

    private static final String BENCH_ID = "bench-press";

    private static AchievementDefinition sessionsDef() {
        return new AchievementDefinition(
                "def-sessions",
                "total_sessions",
                AchievementCategory.EXPERIENCE,
                "Primeiros passos",
                "Treinos concluídos",
                "trophy",
                AchievementRuleType.TOTAL_SESSIONS,
                null,
                1,
                Arrays.asList(
                        new AchievementTier("t-1", 1, "Bronze", 1),
                        new AchievementTier("t-2", 2, "Prata", 10),
                        new AchievementTier("t-3", 3, "Ouro", 50),
                        new AchievementTier("t-4", 4, "Platina", 100)));
    }

    private static AchievementDefinition benchDef() {
        return new AchievementDefinition(
                "def-bench",
                "bench_strength",
                AchievementCategory.STRENGTH,
                "Supino pesado",
                "Maior carga no supino reto com barra",
                "barbell",
                AchievementRuleType.EXERCISE_MAX_WEIGHT_GRAMS,
                BENCH_ID,
                2,
                Arrays.asList(
                        new AchievementTier("b-1", 1, "Bronze", 40_000),
                        new AchievementTier("b-2", 2, "Prata", 60_000),
                        new AchievementTier("b-3", 3, "Ouro", 80_000),
                        new AchievementTier("b-4", 4, "Platina", 100_000)));
    }

    @Test
    public void unlocksAtExactThresholdAndComputesNextTierProgress() {
        AchievementDefinition def = sessionsDef();
        AchievementStats below = new AchievementStats(0, 0, 0, 0, 0, 0, Collections.emptyMap());
        AchievementEvaluation evalZero = AchievementEvaluator.evaluate(
                Collections.singletonList(def), below, Collections.emptyMap());
        assertTrue(evalZero.newlyUnlocked().isEmpty());
        assertEquals(0, evalZero.progress().get(0).progressPercent());
        assertEquals("t-1", evalZero.progress().get(0).nextTier().id());

        // Exact boundary 1 session unlocks Bronze (1) and points nextTier to Prata (10).
        AchievementStats oneSession = new AchievementStats(5, 0, 0, 0, 0, 0, Collections.emptyMap());
        AchievementEvaluation evalOne = AchievementEvaluator.evaluate(
                Collections.singletonList(def), oneSession, Collections.emptyMap());
        assertEquals(1, evalOne.newlyUnlocked().size());
        assertEquals("t-1", evalOne.newlyUnlocked().get(0).tier().id());
        assertEquals("t-2", evalOne.progress().get(0).nextTier().id());
        assertEquals(50, evalOne.progress().get(0).progressPercent());
    }

    @Test
    public void neverRevokesPreviouslyUnlockedTierWhenSessionsAreDeletedPerQ5() {
        AchievementDefinition def = sessionsDef();
        Map<String, UnlockedAchievement> existing = Collections.singletonMap(
                "t-1", new UnlockedAchievement("t-1", def.id(), 1_700_000_000L, "s-1"));
        AchievementStats droppedToZero = AchievementStats.empty();

        AchievementEvaluation eval = AchievementEvaluator.evaluate(
                Collections.singletonList(def), droppedToZero, existing);

        assertTrue(eval.newlyUnlocked().isEmpty());
        AchievementProgress progress = eval.progress().get(0);
        assertTrue("PRODUCT_SPEC §18 Q5 forbids revoking unlocked achievements",
                progress.isUnlocked());
        assertEquals(1, progress.highestUnlockedLevel());
        assertEquals("Bronze", progress.highestUnlockedTier().name());
        assertEquals("t-2", progress.nextTier().id());
    }

    @Test
    public void supportsAllSevenRuleTypesAndPerExerciseWeights() {
        List<AchievementDefinition> defs = Arrays.asList(
                sessionsDef(),
                benchDef(),
                new AchievementDefinition("d-sets", "sets", AchievementCategory.VOLUME,
                        "Volume de séries", "Séries", "sets",
                        AchievementRuleType.TOTAL_SETS_COMPLETED, null, 3,
                        Collections.singletonList(new AchievementTier("s-1", 1, "Bronze", 20))),
                new AchievementDefinition("d-vol", "vol", AchievementCategory.VOLUME,
                        "Toneladas", "Volume", "vol",
                        AchievementRuleType.TOTAL_VOLUME_KG, null, 4,
                        Collections.singletonList(new AchievementTier("v-1", 1, "Bronze", 5_000))),
                new AchievementDefinition("d-con", "con", AchievementCategory.CONSISTENCY,
                        "Consistência", "Dias", "streak",
                        AchievementRuleType.CONSISTENCY_STREAK_DAYS, null, 5,
                        Collections.singletonList(new AchievementTier("c-1", 1, "Bronze", 3))),
                new AchievementDefinition("d-adh", "adh", AchievementCategory.ADHERENCE,
                        "Aderência", "Plano", "plan",
                        AchievementRuleType.ADHERENCE_STREAK_DAYS, null, 6,
                        Collections.singletonList(new AchievementTier("a-1", 1, "Bronze", 3))),
                new AchievementDefinition("d-pr", "prs", AchievementCategory.RECORDS,
                        "Recordes", "PRs", "pr",
                        AchievementRuleType.TOTAL_PERSONAL_RECORDS, null, 7,
                        Collections.singletonList(new AchievementTier("r-1", 1, "Bronze", 1)))
        );

        Map<String, Long> weights = new HashMap<>();
        weights.put(BENCH_ID, 60_000L);
        AchievementStats stats = new AchievementStats(1, 20, 5_000, 3, 3, 1, weights);

        AchievementEvaluation eval = AchievementEvaluator.evaluate(
                defs, stats, Collections.emptyMap());
        // Bench reaches 60kg -> unlocks BOTH Bronze (40kg) and Prata (60kg) in one shot, plus all 6 others.
        assertEquals(8, eval.newlyUnlocked().size());

        AchievementProgress bench = eval.progress().get(1);
        assertEquals(60_000L, bench.currentValue());
        assertEquals("b-3", bench.nextTier().id());
        assertFalse(bench.isCompleted());
    }

    @Test
    public void marksCompletedWhenAllFourTiersAreAlreadyUnlocked() {
        AchievementDefinition def = sessionsDef();
        Map<String, UnlockedAchievement> existing = new HashMap<>();
        for (AchievementTier t : def.tiers()) {
            existing.put(t.id(), new UnlockedAchievement(t.id(), def.id(), 100L, "s"));
        }
        AchievementStats stats = new AchievementStats(120, 0, 0, 0, 0, 0, Collections.emptyMap());
        AchievementEvaluation eval = AchievementEvaluator.evaluate(
                Collections.singletonList(def), stats, existing);

        AchievementProgress p = eval.progress().get(0);
        assertTrue(p.isCompleted());
        assertNull(p.nextTier());
        assertEquals(100, p.progressPercent());
        assertEquals(4, p.highestUnlockedLevel());
    }
}
