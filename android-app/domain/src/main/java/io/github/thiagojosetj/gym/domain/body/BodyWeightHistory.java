package io.github.thiagojosetj.gym.domain.body;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import io.github.thiagojosetj.gym.domain.progress.ProgressWindow;

/**
 * Complete body weight history (PRODUCT_SPEC PRG-05).
 *
 * <p>Chronological order ({@code localDate ASC, measuredAt ASC, id ASC}) feeds charts and delta
 * computation; newest-first feeds the history list below the chart.
 */
public final class BodyWeightHistory {

    private static final Comparator<BodyWeightEntry> CHRONOLOGICAL =
            Comparator.comparing(BodyWeightEntry::localDate)
                    .thenComparingLong(BodyWeightEntry::measuredAt)
                    .thenComparing(BodyWeightEntry::id);

    private static final BodyWeightHistory EMPTY = new BodyWeightHistory(Collections.emptyList());

    private final List<BodyWeightEntry> chronological;
    private final List<BodyWeightEntry> newestFirst;

    public BodyWeightHistory(List<BodyWeightEntry> entries) {
        List<BodyWeightEntry> sorted = entries == null
                ? new ArrayList<>()
                : new ArrayList<>(entries);
        sorted.sort(CHRONOLOGICAL);
        this.chronological = Collections.unmodifiableList(sorted);
        List<BodyWeightEntry> reversed = new ArrayList<>(sorted);
        Collections.reverse(reversed);
        this.newestFirst = Collections.unmodifiableList(reversed);
    }

    public static BodyWeightHistory empty() {
        return EMPTY;
    }

    /** Oldest first, matching chart axis reading. */
    public List<BodyWeightEntry> entriesChronological() {
        return chronological;
    }

    /** Newest first, matching the list below the chart. */
    public List<BodyWeightEntry> entriesNewestFirst() {
        return newestFirst;
    }

    public boolean isEmpty() {
        return chronological.isEmpty();
    }

    public int size() {
        return chronological.size();
    }

    public BodyWeightEntry latest() {
        return chronological.isEmpty() ? null : chronological.get(chronological.size() - 1);
    }

    public BodyWeightEntry previous() {
        return chronological.size() < 2 ? null : chronological.get(chronological.size() - 2);
    }

    /**
     * Delta between the latest two entries, or {@code null} when fewer than two entries exist (a
     * single entry is a baseline, never a delta against zero).
     */
    public BodyWeightDelta latestDelta() {
        if (chronological.size() < 2) {
            return null;
        }
        return BodyWeightDelta.between(latest().weightGrams(), previous().weightGrams());
    }

    /** Slice for the given filter window, oldest first. */
    public List<BodyWeightEntry> windowEntries(ProgressWindow window) {
        ProgressWindow effective = window == null ? ProgressWindow.ALL : window;
        return effective.applyTo(chronological);
    }

    /**
     * Metrics available for charting across the complete history: body weight first, followed by
     * each bioimpedance metric that has at least one recorded value in enum order.
     */
    public List<BodyChartMetric> availableChartMetrics() {
        if (chronological.isEmpty()) {
            return Collections.emptyList();
        }
        List<BodyChartMetric> available = new ArrayList<>();
        available.add(BodyChartMetric.BODY_WEIGHT);
        for (BioimpedanceMetric metric : BioimpedanceMetric.values()) {
            for (BodyWeightEntry entry : chronological) {
                if (entry.bioimpedance().containsKey(metric)) {
                    available.add(BodyChartMetric.fromBioimpedance(metric));
                    break;
                }
            }
        }
        return Collections.unmodifiableList(available);
    }

    /** Builds a series for {@code metric} sliced to {@code window}, omitting missing values. */
    public BodyMetricSeries chartSeries(BodyChartMetric metric, ProgressWindow window) {
        return BodyMetricSeries.fromWindow(metric, windowEntries(window));
    }

    /** At least two points are required to draw a trend line. */
    public boolean hasTrend(ProgressWindow window) {
        return windowEntries(window).size() >= 2;
    }

    public static long minGrams(List<BodyWeightEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new IllegalArgumentException("Cannot compute min from empty entries");
        }
        long min = entries.get(0).weightGrams();
        for (int i = 1; i < entries.size(); i++) {
            min = Math.min(min, entries.get(i).weightGrams());
        }
        return min;
    }

    public static long maxGrams(List<BodyWeightEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new IllegalArgumentException("Cannot compute max from empty entries");
        }
        long max = entries.get(0).weightGrams();
        for (int i = 1; i < entries.size(); i++) {
            max = Math.max(max, entries.get(i).weightGrams());
        }
        return max;
    }
}
