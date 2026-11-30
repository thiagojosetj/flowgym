package io.github.thiagojosetj.gym.domain.body;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.domain.progress.ProgressWindow;

public class BodyWeightHistoryTest {

    @Test
    public void emptyHistoryHasNoLatestDeltaOrTrend() {
        BodyWeightHistory history = BodyWeightHistory.empty();

        assertTrue(history.isEmpty());
        assertEquals(0, history.size());
        assertNull(history.latest());
        assertNull(history.previous());
        assertNull(history.latestDelta());
        assertFalse(history.hasTrend(ProgressWindow.ALL));
        assertTrue(history.entriesChronological().isEmpty());
        assertTrue(history.entriesNewestFirst().isEmpty());
    }

    @Test
    public void singleEntryIsABaselineWithoutDeltaOrTrend() {
        BodyWeightEntry only = entry("1", 80_000L, LocalDate.of(2026, 9, 21), 100L);
        BodyWeightHistory history = new BodyWeightHistory(Collections.singletonList(only));

        assertFalse(history.isEmpty());
        assertEquals(1, history.size());
        assertEquals(only, history.latest());
        assertNull(history.previous());
        // One point is a baseline, never a delta against zero and never a trend line.
        assertNull(history.latestDelta());
        assertFalse(history.hasTrend(ProgressWindow.ALL));
    }

    @Test
    public void sortsChronologicallyAndBreaksSameDayTiesByMeasuredAt() {
        BodyWeightEntry sep21Evening = entry("b", 80_500L, LocalDate.of(2026, 9, 21), 200L);
        BodyWeightEntry sep21Morning = entry("a", 80_000L, LocalDate.of(2026, 9, 21), 100L);
        BodyWeightEntry sep19 = entry("c", 81_000L, LocalDate.of(2026, 9, 19), 50L);

        BodyWeightHistory history = new BodyWeightHistory(
                Arrays.asList(sep21Evening, sep19, sep21Morning));

        assertEquals(Arrays.asList(sep19, sep21Morning, sep21Evening), history.entriesChronological());
        assertEquals(Arrays.asList(sep21Evening, sep21Morning, sep19), history.entriesNewestFirst());
        assertEquals(sep21Evening, history.latest());
        assertEquals(sep21Morning, history.previous());
        assertTrue(history.hasTrend(ProgressWindow.ALL));
    }

    @Test
    public void computesUpDownAndUnchangedDeltas() {
        BodyWeightHistory up = new BodyWeightHistory(Arrays.asList(
                entry("1", 79_500L, LocalDate.of(2026, 9, 19), 1L),
                entry("2", 80_200L, LocalDate.of(2026, 9, 21), 2L)));
        BodyWeightDelta upDelta = up.latestDelta();
        assertNotNull(upDelta);
        assertEquals(700L, upDelta.deltaGrams());
        assertEquals(BodyWeightDelta.Direction.UP, upDelta.direction());

        BodyWeightHistory down = new BodyWeightHistory(Arrays.asList(
                entry("1", 80_200L, LocalDate.of(2026, 9, 19), 1L),
                entry("2", 79_400L, LocalDate.of(2026, 9, 21), 2L)));
        BodyWeightDelta downDelta = down.latestDelta();
        assertNotNull(downDelta);
        assertEquals(-800L, downDelta.deltaGrams());
        assertEquals(BodyWeightDelta.Direction.DOWN, downDelta.direction());

        BodyWeightHistory same = new BodyWeightHistory(Arrays.asList(
                entry("1", 80_000L, LocalDate.of(2026, 9, 19), 1L),
                entry("2", 80_000L, LocalDate.of(2026, 9, 21), 2L)));
        BodyWeightDelta sameDelta = same.latestDelta();
        assertNotNull(sameDelta);
        assertEquals(0L, sameDelta.deltaGrams());
        assertEquals(BodyWeightDelta.Direction.UNCHANGED, sameDelta.direction());
    }

    @Test
    public void windowEntriesTakesLatestEntriesOldestFirstAndMinMaxTrackRange() {
        BodyWeightHistory history = new BodyWeightHistory(Arrays.asList(
                entry("1", 82_000L, LocalDate.of(2026, 9, 10), 1L),
                entry("2", 81_500L, LocalDate.of(2026, 9, 12), 2L),
                entry("3", 81_000L, LocalDate.of(2026, 9, 14), 3L),
                entry("4", 80_800L, LocalDate.of(2026, 9, 16), 4L),
                entry("5", 80_300L, LocalDate.of(2026, 9, 18), 5L),
                entry("6", 80_000L, LocalDate.of(2026, 9, 20), 6L)));

        List<BodyWeightEntry> lastFive = history.windowEntries(ProgressWindow.LAST_5);
        assertEquals(5, lastFive.size());
        assertEquals("2", lastFive.get(0).id());
        assertEquals("6", lastFive.get(4).id());
        assertEquals(80_000L, BodyWeightHistory.minGrams(lastFive));
        assertEquals(81_500L, BodyWeightHistory.maxGrams(lastFive));
    }

    private static BodyWeightEntry entry(String id, long grams, LocalDate date, long measuredAt) {
        return new BodyWeightEntry(id, grams, date, measuredAt, null);
    }
}
