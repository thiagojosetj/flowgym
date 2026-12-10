package io.github.thiagojosetj.gym.domain.body;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import io.github.thiagojosetj.gym.domain.progress.ProgressWindow;

public class BodyMetricSeriesTest {

    @Test
    public void scalesTenthsForPercentagesAndVisceralFatAndPreservesWholeGramsForMass() {
        Map<BioimpedanceMetric, Double> bio = new EnumMap<>(BioimpedanceMetric.class);
        bio.put(BioimpedanceMetric.BODY_FAT_PERCENT, 16.5d);
        bio.put(BioimpedanceMetric.WATER_PERCENT, 59.8d);
        bio.put(BioimpedanceMetric.VISCERAL_FAT, 7.2d);
        bio.put(BioimpedanceMetric.MUSCLE_MASS_GRAMS, 38_450.0d);

        BodyWeightEntry entry = new BodyWeightEntry(
                "e1", 80_200L, LocalDate.of(2026, 9, 21), 100L, null, bio);

        assertEquals(Long.valueOf(80_200L), BodyChartMetric.BODY_WEIGHT.extractPlotValue(entry));
        assertEquals(Long.valueOf(165L), BodyChartMetric.BODY_FAT_PERCENT.extractPlotValue(entry));
        assertEquals(16.5d, BodyChartMetric.BODY_FAT_PERCENT.fromPlotValue(165L), 0.0001d);
        assertEquals(Long.valueOf(598L), BodyChartMetric.WATER_PERCENT.extractPlotValue(entry));
        assertEquals(59.8d, BodyChartMetric.WATER_PERCENT.fromPlotValue(598L), 0.0001d);
        assertEquals(Long.valueOf(72L), BodyChartMetric.VISCERAL_FAT.extractPlotValue(entry));
        assertEquals(7.2d, BodyChartMetric.VISCERAL_FAT.fromPlotValue(72L), 0.0001d);
        assertEquals(Long.valueOf(38_450L), BodyChartMetric.MUSCLE_MASS_GRAMS.extractPlotValue(entry));
        assertEquals(38_450.0d, BodyChartMetric.MUSCLE_MASS_GRAMS.fromPlotValue(38_450L), 0.0001d);

        // Unrecorded optional metrics return null, never 0.
        assertNull(BodyChartMetric.LEAN_MASS_GRAMS.extractPlotValue(entry));
        assertNull(BodyChartMetric.FAT_MASS_GRAMS.extractPlotValue(entry));
    }

    @Test
    public void omitsMissingBioimpedanceEntriesInsteadOfInventingZero() {
        BodyWeightEntry e1 = entry("e1", 82_000L, LocalDate.of(2026, 9, 10), 1L,
                Collections.singletonMap(BioimpedanceMetric.BODY_FAT_PERCENT, 18.2d));
        BodyWeightEntry e2 = entry("e2", 81_500L, LocalDate.of(2026, 9, 12), 2L,
                Collections.emptyMap());
        BodyWeightEntry e3 = entry("e3", 81_000L, LocalDate.of(2026, 9, 14), 3L,
                Collections.singletonMap(BioimpedanceMetric.BODY_FAT_PERCENT, 17.6d));

        BodyWeightHistory history = new BodyWeightHistory(Arrays.asList(e3, e1, e2));
        BodyMetricSeries series = history.chartSeries(
                BodyChartMetric.BODY_FAT_PERCENT, ProgressWindow.ALL);

        assertEquals(BodyChartMetric.BODY_FAT_PERCENT, series.metric());
        assertEquals(3, series.windowEntryCount());
        assertEquals(1, series.omittedWithoutMetric());
        assertTrue(series.hasTrend());
        assertEquals(2, series.points().size());
        assertEquals("e1", series.points().get(0).entryId());
        assertEquals(182L, series.points().get(0).plotValue());
        assertEquals("e3", series.points().get(1).entryId());
        assertEquals(176L, series.points().get(1).plotValue());
        assertEquals(176L, series.minPlotValue());
        assertEquals(182L, series.maxPlotValue());
    }

    @Test
    public void hasTrendIsFalseForZeroOrOnePoint() {
        BodyWeightEntry onlyWeight = entry("e1", 80_000L, LocalDate.of(2026, 9, 10), 1L,
                Collections.emptyMap());
        BodyWeightEntry withOneFat = entry("e2", 79_500L, LocalDate.of(2026, 9, 12), 2L,
                Collections.singletonMap(BioimpedanceMetric.BODY_FAT_PERCENT, 17.0d));
        BodyWeightHistory history = new BodyWeightHistory(Arrays.asList(onlyWeight, withOneFat));

        BodyMetricSeries singlePoint = history.chartSeries(
                BodyChartMetric.BODY_FAT_PERCENT, ProgressWindow.ALL);
        assertFalse(singlePoint.isEmpty());
        assertFalse(singlePoint.hasTrend());
        assertEquals(1, singlePoint.points().size());
        assertEquals(1, singlePoint.omittedWithoutMetric());

        BodyMetricSeries emptyMetric = history.chartSeries(
                BodyChartMetric.WATER_PERCENT, ProgressWindow.ALL);
        assertTrue(emptyMetric.isEmpty());
        assertFalse(emptyMetric.hasTrend());
        assertEquals(2, emptyMetric.omittedWithoutMetric());
    }

    @Test
    public void availableChartMetricsIncludesOnlyRecordedMetricsInEnumOrder() {
        assertTrue(BodyWeightHistory.empty().availableChartMetrics().isEmpty());

        BodyWeightHistory weightOnly = new BodyWeightHistory(Collections.singletonList(
                entry("e1", 80_000L, LocalDate.of(2026, 9, 10), 1L, Collections.emptyMap())));
        assertEquals(Collections.singletonList(BodyChartMetric.BODY_WEIGHT),
                weightOnly.availableChartMetrics());

        Map<BioimpedanceMetric, Double> bio1 = new EnumMap<>(BioimpedanceMetric.class);
        bio1.put(BioimpedanceMetric.VISCERAL_FAT, 8.0d);
        Map<BioimpedanceMetric, Double> bio2 = new EnumMap<>(BioimpedanceMetric.class);
        bio2.put(BioimpedanceMetric.BODY_FAT_PERCENT, 16.4d);
        bio2.put(BioimpedanceMetric.MUSCLE_MASS_GRAMS, 39_000.0d);

        BodyWeightHistory mixed = new BodyWeightHistory(Arrays.asList(
                entry("e1", 80_000L, LocalDate.of(2026, 9, 10), 1L, bio1),
                entry("e2", 79_800L, LocalDate.of(2026, 9, 15), 2L, bio2)));

        assertEquals(Arrays.asList(
                BodyChartMetric.BODY_WEIGHT,
                BodyChartMetric.BODY_FAT_PERCENT,
                BodyChartMetric.MUSCLE_MASS_GRAMS,
                BodyChartMetric.VISCERAL_FAT),
                mixed.availableChartMetrics());
    }

    @Test
    public void chartSeriesAppliesProgressWindowBeforeFilteringMissingMetric() {
        // 6 entries: oldest one has water %, newest 5 do NOT have water %.
        List<BodyWeightEntry> entries = Arrays.asList(
                entry("e1", 82_000L, LocalDate.of(2026, 9, 10), 1L,
                        Collections.singletonMap(BioimpedanceMetric.WATER_PERCENT, 60.0d)),
                entry("e2", 81_500L, LocalDate.of(2026, 9, 11), 2L, Collections.emptyMap()),
                entry("e3", 81_000L, LocalDate.of(2026, 9, 12), 3L, Collections.emptyMap()),
                entry("e4", 80_500L, LocalDate.of(2026, 9, 13), 4L, Collections.emptyMap()),
                entry("e5", 80_200L, LocalDate.of(2026, 9, 14), 5L, Collections.emptyMap()),
                entry("e6", 80_000L, LocalDate.of(2026, 9, 15), 6L, Collections.emptyMap()));
        BodyWeightHistory history = new BodyWeightHistory(entries);

        BodyMetricSeries last5 = history.chartSeries(
                BodyChartMetric.WATER_PERCENT, ProgressWindow.LAST_5);
        assertEquals(5, last5.windowEntryCount());
        assertEquals(5, last5.omittedWithoutMetric());
        assertTrue(last5.isEmpty());
        assertFalse(last5.hasTrend());
    }

    private static BodyWeightEntry entry(String id, long grams, LocalDate date, long measuredAt,
                                         Map<BioimpedanceMetric, Double> bio) {
        return new BodyWeightEntry(id, grams, date, measuredAt, null, bio);
    }
}
