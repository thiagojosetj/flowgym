package io.github.thiagojosetj.gym.domain.progress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.domain.model.Laterality;
import io.github.thiagojosetj.gym.domain.model.LoadBasis;
import io.github.thiagojosetj.gym.domain.model.RepRange;
import io.github.thiagojosetj.gym.domain.model.SideMode;
import io.github.thiagojosetj.gym.domain.model.TrackingType;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.session.LoggedSet;
import io.github.thiagojosetj.gym.domain.session.SessionExercise;
import io.github.thiagojosetj.gym.domain.session.SetStatus;
import io.github.thiagojosetj.gym.domain.session.SetValues;

/**
 * Chronological personal-record derivation rules (PRODUCT_SPEC §10).
 */
public class PersonalRecordHistoryTest {

    @Test
    public void firstOccurrenceSetsBaselinesAndSubsequentStrictlyBetterSetsRecordAchievements() {
        List<PersonalRecordEntry> entries = PersonalRecordHistory.of(Arrays.asList(
                appearance("s1", "2026-09-21", 1_000L, bench(
                        working("a1", kg(40), 10, 1_100L),
                        working("a2", kg(40), 8, 1_200L))),
                appearance("s2", "2026-09-28", 2_000L, bench(
                        working("b1", kg(45), 10, 2_100L)))));

        // Session 1: MAX_WEIGHT (40 kg), MAX_SET_VOLUME (400 kg), MAX_SESSION_VOLUME (720 kg),
        // MAX_REPS_AT_WEIGHT (40 kg -> 10 reps) — all baselines.
        List<PersonalRecordEntry> s1 = ofSession(entries, "s1");
        assertEquals(4, s1.size());
        for (PersonalRecordEntry entry : s1) {
            assertTrue("first occurrence must be baseline: " + entry, entry.isBaseline());
            assertFalse(entry.isAchievement());
        }

        // Session 2: beats MAX_WEIGHT (45 kg), MAX_SET_VOLUME (450 kg), and establishes a new
        // baseline for MAX_REPS_AT_WEIGHT at 45 kg (first time at 45 kg); 450 < 720 so session
        // volume is NOT beaten.
        List<PersonalRecordEntry> s2 = ofSession(entries, "s2");
        assertEquals(3, s2.size());
        PersonalRecordEntry s2Weight = findType(s2, PersonalRecordType.MAX_WEIGHT);
        assertFalse(s2Weight.isBaseline());
        assertTrue(s2Weight.isAchievement());
        assertEquals(45_000L, s2Weight.value());
        PersonalRecordEntry s2SetVol = findType(s2, PersonalRecordType.MAX_SET_VOLUME);
        assertFalse(s2SetVol.isBaseline());
        assertEquals(450_000L, s2SetVol.value());
        PersonalRecordEntry s2Reps = findType(s2, PersonalRecordType.MAX_REPS_AT_WEIGHT);
        assertTrue("first occurrence of 45 kg is baseline", s2Reps.isBaseline());
        assertEquals(45_000L, s2Reps.weightGrams().longValue());
        assertEquals(10, s2Reps.value());
        assertNull(findTypeOrNull(s2, PersonalRecordType.MAX_SESSION_VOLUME));
    }

    @Test
    public void tieNeverEmitsANewRecord() {
        List<PersonalRecordEntry> entries = PersonalRecordHistory.of(Arrays.asList(
                appearance("s1", "2026-09-21", 1_000L, bench(working("a1", kg(40), 10, 1_100L))),
                appearance("s2", "2026-09-28", 2_000L, bench(working("b1", kg(40), 10, 2_100L)))));

        assertEquals(4, entries.size());
        assertTrue(ofSession(entries, "s2").isEmpty());
    }

    @Test
    public void barbellAndDumbbellTieOnMaxWeightButStayDistinctForRepsAtWeightAndPreserveBasis() {
        List<PersonalRecordEntry> entries = PersonalRecordHistory.of(Arrays.asList(
                appearance("s1", "2026-09-21", 1_000L, exercise("ex-press", "Desenvolvimento",
                        TrackingType.WEIGHT_REPS, LoadBasis.PER_IMPLEMENT, 2,
                        working("a1", kg(12), 10, 1_100L))),
                appearance("s2", "2026-09-28", 2_000L, exercise("ex-press", "Desenvolvimento",
                        TrackingType.WEIGHT_REPS, LoadBasis.TOTAL, 1,
                        working("b1", kg(12), 15, 2_100L)))));

        // s1 sets MAX_WEIGHT 12 kg PER_IMPLEMENT (baseline). s2 ties 12_000 g on TOTAL -> NOT a PR
        // per §10. Yet MAX_REPS_AT_WEIGHT keeps (12_000, TOTAL) distinct from (12_000, PER_IMPLEMENT).
        List<PersonalRecordEntry> s1 = ofSession(entries, "s1");
        assertEquals(LoadBasis.PER_IMPLEMENT, findType(s1, PersonalRecordType.MAX_WEIGHT).loadBasis());
        assertTrue(findType(s1, PersonalRecordType.MAX_WEIGHT).isLoadPerImplement());

        List<PersonalRecordEntry> s2 = ofSession(entries, "s2");
        assertNull("equal grams must not emit MAX_WEIGHT PR",
                findTypeOrNull(s2, PersonalRecordType.MAX_WEIGHT));
        PersonalRecordEntry s2Reps = findType(s2, PersonalRecordType.MAX_REPS_AT_WEIGHT);
        assertEquals(LoadBasis.TOTAL, s2Reps.loadBasis());
        assertFalse(s2Reps.isLoadPerImplement());
        assertEquals(15, s2Reps.value());
        assertTrue(s2Reps.isBaseline());
    }

    @Test
    public void multipleSetsInOneSessionEmitAtMostOneMilestonePerCategory() {
        List<PersonalRecordEntry> entries = PersonalRecordHistory.of(Arrays.asList(
                appearance("s1", "2026-09-21", 1_000L, bench(working("a1", kg(30), 8, 1_100L))),
                appearance("s2", "2026-09-28", 2_000L, bench(
                        working("b1", kg(40), 8, 2_100L),
                        working("b2", kg(50), 8, 2_200L)))));

        List<PersonalRecordEntry> s2 = ofSession(entries, "s2");
        long maxWeightCount = s2.stream()
                .filter(e -> e.recordType() == PersonalRecordType.MAX_WEIGHT).count();
        assertEquals(1, maxWeightCount);
        assertEquals(50_000L, findType(s2, PersonalRecordType.MAX_WEIGHT).value());
        assertEquals("b2", findType(s2, PersonalRecordType.MAX_WEIGHT).setLogId());
    }

    @Test
    public void dropSetHeaviestSegmentCountsForMaxWeightAndSegmentsSumIntoSetVolume() {
        LoggedSet dropSet = withSegments(
                working("a1", kg(40), 10, 1_100L),
                working("a1-drop", kg(45), 6, 1_150L));
        List<PersonalRecordEntry> entries = PersonalRecordHistory.of(Collections.singletonList(
                appearance("s1", "2026-09-21", 1_000L, bench(dropSet))));

        PersonalRecordEntry maxWeight = findType(entries, PersonalRecordType.MAX_WEIGHT);
        assertEquals(45_000L, maxWeight.value());
        assertEquals("a1-drop", maxWeight.setLogId());
        // 40*10 + 45*6 = 670 kg set volume
        assertEquals(670_000L, findType(entries, PersonalRecordType.MAX_SET_VOLUME).value());
    }

    @Test
    public void warmUpsAndSkippedSetsAreExcludedFromAllRecords() {
        List<PersonalRecordEntry> entries = PersonalRecordHistory.of(Collections.singletonList(
                appearance("s1", "2026-09-21", 1_000L, bench(
                        warmUp("w1", kg(100), 5, 1_050L),
                        skipped("sk1", kg(120)),
                        working("a1", kg(40), 10, 1_100L)))));

        assertEquals(40_000L, findType(entries, PersonalRecordType.MAX_WEIGHT).value());
    }

    @Test
    public void assistedBodyweightProgressAndUnweightedBodyweightFollowSection10() {
        List<PersonalRecordEntry> assisted = PersonalRecordHistory.of(Arrays.asList(
                appearance("s1", "2026-09-21", 1_000L, pullUps(working("a1", kg(-20), 8, 1_100L))),
                appearance("s2", "2026-09-28", 2_000L, pullUps(working("b1", kg(-10), 8, 2_100L)))));

        List<PersonalRecordEntry> s2 = ofSession(assisted, "s2");
        assertEquals(-10_000L, findType(s2, PersonalRecordType.MAX_WEIGHT).value());
        assertNull(findTypeOrNull(assisted, PersonalRecordType.MAX_SET_VOLUME));
        assertNull(findTypeOrNull(assisted, PersonalRecordType.MAX_SESSION_VOLUME));

        List<PersonalRecordEntry> unweighted = PersonalRecordHistory.of(Collections.singletonList(
                appearance("s1", "2026-09-21", 1_000L, pullUps(working("a1", null, 12, 1_100L)))));
        assertTrue(unweighted.isEmpty());
    }

    @Test
    public void twoAppearancesInOneSessionSumIntoSingleSessionVolumeRecord() {
        List<PersonalRecordEntry> entries = PersonalRecordHistory.of(Arrays.asList(
                appearance("s1", "2026-09-21", 1_000L, bench(working("a1", kg(40), 10, 1_100L))),
                appearance("s1", "2026-09-21", 1_000L, bench(working("a2", kg(40), 10, 1_200L)))));

        assertEquals(800_000L, findType(entries, PersonalRecordType.MAX_SESSION_VOLUME).value());
    }

    // ------------------------------------------------------------------ helpers

    private static List<PersonalRecordEntry> ofSession(List<PersonalRecordEntry> entries,
                                                       String sessionId) {
        return entries.stream().filter(e -> sessionId.equals(e.sessionId())).toList();
    }

    private static PersonalRecordEntry findType(List<PersonalRecordEntry> entries,
                                                  PersonalRecordType type) {
        PersonalRecordEntry found = findTypeOrNull(entries, type);
        if (found == null) {
            throw new AssertionError("Missing " + type + " in " + entries);
        }
        return found;
    }

    private static PersonalRecordEntry findTypeOrNull(List<PersonalRecordEntry> entries,
                                                        PersonalRecordType type) {
        for (PersonalRecordEntry entry : entries) {
            if (entry.recordType() == type) {
                return entry;
            }
        }
        return null;
    }

    private static ExerciseAppearance appearance(String sessionId, String day, long endedAt,
                                                 SessionExercise exercise) {
        return new ExerciseAppearance(sessionId, day, endedAt - 100L, endedAt, exercise);
    }

    private static Weight kg(double value) {
        return Weight.of(value, WeightUnit.KILOGRAM);
    }

    private static LoggedSet working(String id, Weight weight, int reps, long completedAt) {
        return new LoggedSet(id, 0, 1, null, null, true, RepRange.exactly(reps), null, null, 90,
                new SetValues(weight, reps, null, null, null), SetStatus.COMPLETED, completedAt,
                null, null, Collections.emptyList());
    }

    private static LoggedSet skipped(String id, Weight weight) {
        return new LoggedSet(id, 0, 1, null, null, true, RepRange.exactly(10), null, null, 90,
                new SetValues(weight, 10, null, null, null), SetStatus.SKIPPED, null, null, null,
                Collections.emptyList());
    }

    private static LoggedSet warmUp(String id, Weight weight, int reps, long completedAt) {
        return new LoggedSet(id, 0, null, "tech-warmup", "AQ", false, RepRange.exactly(reps), null,
                null, 60, new SetValues(weight, reps, null, null, null), SetStatus.COMPLETED,
                completedAt, null, null, Collections.emptyList());
    }

    private static LoggedSet withSegments(LoggedSet parent, LoggedSet... segments) {
        return new LoggedSet(parent.id(), parent.position(), parent.workingNumber(),
                parent.techniqueId(), parent.techniqueCode(), parent.countsAsWorkingSet(),
                parent.plannedReps(), parent.plannedWeight(), parent.plannedDurationSeconds(),
                parent.plannedRestSeconds(), parent.values(), parent.status(),
                parent.completedAt(), parent.notes(), parent.previous(), Arrays.asList(segments));
    }

    private static SessionExercise bench(LoggedSet... sets) {
        return exercise("ex-bench", "Supino reto com barra", TrackingType.WEIGHT_REPS,
                LoadBasis.TOTAL, 1, sets);
    }

    private static SessionExercise pullUps(LoggedSet... sets) {
        return exercise("ex-pullup", "Barra fixa", TrackingType.BODYWEIGHT_REPS, LoadBasis.TOTAL,
                1, sets);
    }

    private static SessionExercise exercise(String exerciseId, String name, TrackingType tracking,
                                            LoadBasis basis, int implementsCount,
                                            LoggedSet... sets) {
        return new SessionExercise("se-" + exerciseId, exerciseId, 0, name, tracking, basis,
                implementsCount, Laterality.BILATERAL, SideMode.COMBINED, 90, null, null, null,
                Arrays.asList(sets));
    }
}
