package io.github.thiagojosetj.gym.data.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.BodyWeightDao;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.row.BodyWeightRow;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.progress.BodyWeightEntry;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/** Manual body-weight entries. A measurement and its metric are written together. */
public final class BodyWeightRepository {
    private final AppDatabase database;
    private final BodyWeightDao dao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final IdGenerator ids;

    public BodyWeightRepository(AppDatabase database, UserRepository users, AppExecutors executors,
                                Clock clock, Supplier<ZoneId> zone, IdGenerator ids) {
        this.database = database;
        this.dao = database.bodyWeightDao();
        this.users = users;
        this.executors = executors;
        this.clock = clock;
        this.zone = zone;
        this.ids = ids;
    }

    public record History(List<BodyWeightEntry> entries, int invalidCount) {}

    public LiveData<History> observe() {
        return Transformations.map(dao.observe(), rows -> {
            List<BodyWeightEntry> entries = new ArrayList<>();
            int invalidCount = 0;
            for (BodyWeightRow row : rows) {
                // Imported values must be whole grams within the Weight range.
                if (row.value > 0 && row.value <= Weight.MAX_ABS_GRAMS
                        && row.value == (long) row.value
                        && row.offsetSeconds >= java.time.ZoneOffset.MIN.getTotalSeconds()
                        && row.offsetSeconds <= java.time.ZoneOffset.MAX.getTotalSeconds()) {
                    entries.add(new BodyWeightEntry(row.id, row.measuredAt, row.localDate,
                            Weight.ofGrams((long) row.value), row.offsetSeconds, "MANUAL".equals(row.source)));
                } else {
                    invalidCount++;
                }
            }
            return new History(Collections.unmodifiableList(entries), invalidCount);
        });
    }

    public void add(Weight weight, Runnable onDone, Consumer<Throwable> onError) {
        if (weight == null || weight.grams() <= 0) {
            onError.accept(new IllegalArgumentException("Body weight must be positive"));
            return;
        }
        executors.runOnDisk(() -> {
            database.runInTransaction(() -> {
                long now = clock.millis();
                String owner = users.requireCurrentUserId();
                BodyMetricDefinitionEntity definition = new BodyMetricDefinitionEntity();
                definition.id = "body-weight";
                definition.code = "WEIGHT";
                definition.name = "Peso corporal";
                definition.unit = "g";
                dao.insertDefinition(definition);
                String metricId = dao.weightDefinitionId();
                if (metricId == null) {
                    throw new IllegalStateException("Weight metric definition unavailable");
                }
                BodyMeasurementEntity measurement = new BodyMeasurementEntity();
                measurement.id = ids.newId();
                measurement.ownerUserId = owner;
                measurement.measuredAt = now;
                java.time.ZonedDateTime local = Instant.ofEpochMilli(now).atZone(zone.get());
                measurement.localDate = local.toLocalDate().toString();
                measurement.offsetSeconds = local.getOffset().getTotalSeconds();
                measurement.createdAt = now;
                measurement.updatedAt = now;
                dao.insertMeasurement(measurement);
                BodyMetricValueEntity value = new BodyMetricValueEntity();
                value.id = ids.newId();
                value.measurementId = measurement.id;
                value.metricId = metricId;
                // All supported whole gram values are exactly representable in a double.
                value.value = weight.grams();
                dao.insertValue(value);
            });
            return null;
        }, ignored -> onDone.run(), onError);
    }

    public void delete(String id, Runnable onDone, Consumer<Throwable> onError) {
        executors.runOnDisk(() -> {
            dao.delete(id, clock.millis());
            return null;
        }, ignored -> onDone.run(), onError);
    }
}
