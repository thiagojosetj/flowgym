package io.github.thiagojosetj.gym.data.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.BodyWeightDao;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.row.BodyCompositionRow;
import io.github.thiagojosetj.gym.domain.progress.BodyCompositionMetric;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/** Manual body composition measurements. Each measurement and its values are saved together. */
public final class BodyCompositionRepository {
    public record Entry(String id, long measuredAt, int offsetSeconds, Map<String, Long> values) {}
    public record History(List<Entry> entries, int invalidCount) {}

    private final AppDatabase db;
    private final BodyWeightDao dao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final IdGenerator ids;

    public BodyCompositionRepository(AppDatabase db, UserRepository users, AppExecutors executors,
                                     Clock clock, Supplier<ZoneId> zone, IdGenerator ids) {
        this.db = db;
        this.dao = db.bodyWeightDao();
        this.users = users;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
        this.ids = ids;
    }

    public LiveData<History> observe() {
        return Transformations.map(dao.observeComposition(), rows -> {
            Map<String, List<BodyCompositionRow>> grouped = new LinkedHashMap<>();
            for (BodyCompositionRow row : rows) {
                grouped.computeIfAbsent(row.id, ignored -> new ArrayList<>()).add(row);
            }
            List<Entry> entries = new ArrayList<>();
            int invalid = 0;
            for (List<BodyCompositionRow> group : grouped.values()) {
                BodyCompositionRow first = group.get(0);
                Map<String, Long> values = new LinkedHashMap<>();
                try {
                    if (first.offsetSeconds < -64800 || first.offsetSeconds > 64800) {
                        throw new IllegalArgumentException("Invalid offset");
                    }
                    for (BodyCompositionRow row : group) {
                        BodyCompositionMetric metric = metric(row.code);
                        if (metric == null || !metric.unit().equals(row.unit) || row.value == null
                                || !Double.isFinite(row.value)) throw new IllegalArgumentException("Invalid metric");
                        long value = new BigDecimal(row.value).longValueExact();
                        if (values.put(row.code, value) != null) throw new IllegalArgumentException("Duplicate metric");
                    }
                    BodyCompositionMetric.validate(values);
                    entries.add(new Entry(first.id, first.measuredAt, first.offsetSeconds,
                            Collections.unmodifiableMap(values)));
                } catch (IllegalArgumentException | ArithmeticException error) {
                    invalid++;
                }
            }
            return new History(Collections.unmodifiableList(entries), invalid);
        });
    }

    public void add(Map<String, Long> values, Runnable onDone, Consumer<Throwable> onError) {
        Map<String, Long> copy;
        try {
            copy = new LinkedHashMap<>(values);
            BodyCompositionMetric.validate(copy);
            for (Long value : copy.values()) {
                if (new BigDecimal(value.doubleValue()).compareTo(BigDecimal.valueOf(value)) != 0) {
                    throw new IllegalArgumentException("Metric cannot be stored exactly");
                }
            }
        } catch (RuntimeException error) {
            onError.accept(error);
            return;
        }
        executors.runOnDisk(() -> {
            db.runInTransaction(() -> {
                java.time.Instant instant = clock.instant();
                long now = instant.toEpochMilli();
                ZonedDateTime local = instant.atZone(zone.get());
                BodyMeasurementEntity m = new BodyMeasurementEntity();
                m.id = ids.newId();
                m.ownerUserId = users.requireCurrentUserId();
                m.measuredAt = now;
                m.localDate = local.toLocalDate().toString();
                m.offsetSeconds = local.getOffset().getTotalSeconds();
                m.source = "MANUAL_COMPOSITION";
                m.createdAt = now;
                m.updatedAt = now;
                dao.insertMeasurement(m);
                for (Map.Entry<String, Long> entry : copy.entrySet()) {
                    BodyCompositionMetric metric = metric(entry.getKey());
                    if (metric == null) throw new IllegalArgumentException("Unknown metric");
                    BodyMetricDefinitionEntity d = new BodyMetricDefinitionEntity();
                    d.id = "body-" + metric.code().toLowerCase(java.util.Locale.ROOT);
                    d.code = metric.code();
                    d.name = metric.name();
                    d.unit = metric.unit();
                    d.sortOrder = metric.order();
                    dao.insertDefinition(d);
                    String metricId = dao.definitionId(d.code, d.unit);
                    if (metricId == null) throw new IllegalStateException("Metric definition unavailable");
                    BodyMetricValueEntity v = new BodyMetricValueEntity();
                    v.id = ids.newId();
                    v.measurementId = m.id;
                    v.metricId = metricId;
                    v.value = entry.getValue();
                    dao.insertValue(v);
                }
            });
            return null;
        }, ignored -> onDone.run(), onError);
    }

    public void delete(String id, Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            db.runInTransaction(() -> dao.deleteComposition(id, clock.millis()));
            return null;
        }, ignored -> onDone.run(), onError);
    }

    private static BodyCompositionMetric metric(String code) {
        for (BodyCompositionMetric metric : BodyCompositionMetric.all()) {
            if (metric.code().equals(code)) return metric;
        }
        return null;
    }
}
