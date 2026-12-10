package io.github.thiagojosetj.gym.domain.body;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Filtered series for one {@link BodyChartMetric} inside a {@code ProgressWindow}.
 *
 * <p>Entries that did not record the optional metric are excluded rather than plotted as zero, and
 * {@link #omittedWithoutMetric()} counts them explicitly so the UI never discards data silently.
 */
public final class BodyMetricSeries {

    public record Point(String entryId, LocalDate localDate, long plotValue) {
        public Point {
            if (entryId == null || entryId.trim().isEmpty()) {
                throw new IllegalArgumentException("Point entryId is required");
            }
            if (localDate == null) {
                throw new IllegalArgumentException("Point localDate is required");
            }
        }
    }

    private final BodyChartMetric metric;
    private final List<Point> points;
    private final int windowEntryCount;
    private final int omittedWithoutMetric;

    private BodyMetricSeries(BodyChartMetric metric, List<Point> points,
                             int windowEntryCount, int omittedWithoutMetric) {
        this.metric = metric;
        this.points = Collections.unmodifiableList(points);
        this.windowEntryCount = windowEntryCount;
        this.omittedWithoutMetric = omittedWithoutMetric;
    }

    public static BodyMetricSeries fromWindow(BodyChartMetric metric,
                                              List<BodyWeightEntry> windowEntries) {
        BodyChartMetric effectiveMetric = metric == null ? BodyChartMetric.BODY_WEIGHT : metric;
        List<BodyWeightEntry> entries = windowEntries == null
                ? Collections.<BodyWeightEntry>emptyList()
                : windowEntries;
        List<Point> extracted = new ArrayList<>();
        for (BodyWeightEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            Long plotValue = effectiveMetric.extractPlotValue(entry);
            if (plotValue != null) {
                extracted.add(new Point(entry.id(), entry.localDate(), plotValue));
            }
        }
        int total = entries.size();
        int omitted = total - extracted.size();
        return new BodyMetricSeries(effectiveMetric, extracted, total, omitted);
    }

    public BodyChartMetric metric() {
        return metric;
    }

    /** Plotted points oldest first. */
    public List<Point> points() {
        return points;
    }

    public int windowEntryCount() {
        return windowEntryCount;
    }

    public int omittedWithoutMetric() {
        return omittedWithoutMetric;
    }

    /** At least two points are required to draw a trend line. */
    public boolean hasTrend() {
        return points.size() >= 2;
    }

    public boolean isEmpty() {
        return points.isEmpty();
    }

    public long minPlotValue() {
        if (points.isEmpty()) {
            throw new IllegalStateException("Cannot compute min from empty series");
        }
        long min = points.get(0).plotValue();
        for (int i = 1; i < points.size(); i++) {
            min = Math.min(min, points.get(i).plotValue());
        }
        return min;
    }

    public long maxPlotValue() {
        if (points.isEmpty()) {
            throw new IllegalStateException("Cannot compute max from empty series");
        }
        long max = points.get(0).plotValue();
        for (int i = 1; i < points.size(); i++) {
            max = Math.max(max, points.get(i).plotValue());
        }
        return max;
    }
}
