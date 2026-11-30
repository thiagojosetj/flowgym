package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.BodyMeasurementDao;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.row.BodyWeightRow;
import io.github.thiagojosetj.gym.domain.body.BodyWeightEntry;
import io.github.thiagojosetj.gym.domain.body.BodyWeightHistory;
import io.github.thiagojosetj.gym.domain.body.BodyWeightRules;
import io.github.thiagojosetj.gym.domain.util.IdGenerator;

/**
 * Body measurements of the current user (PRODUCT_SPEC PRG-05 / §15).
 *
 * <p>Concrete class per ADR-0017. Writes run on the single disk executor; reads are observable via
 * Room's LiveData so the screen always reflects the database.
 */
public final class BodyMeasurementRepository {

    public static final class MeasurementNotFoundException extends Exception {
        public MeasurementNotFoundException(String id) {
            super("Body measurement not found: " + id);
        }
    }

    private final AppDatabase database;
    private final BodyMeasurementDao dao;
    private final UserRepository users;
    private final AppExecutors executors;
    private final Clock clock;
    private final IdGenerator ids;

    public BodyMeasurementRepository(AppDatabase database, UserRepository users,
                                     AppExecutors executors, Clock clock, IdGenerator ids) {
        this.database = database;
        this.dao = database.bodyMeasurementDao();
        this.users = users;
        this.executors = executors;
        this.clock = clock;
        this.ids = ids;
    }

    /** Seeds built-in body metric definitions on a fresh database (runs on diskIO at startup). */
    public void ensureDefinitions() {
        dao.insertDefinitionIfAbsent(BodyMetricDefinitionEntity.bodyWeight());
    }

    public LiveData<BodyWeightHistory> observeBodyWeightHistory() {
        return Transformations.map(dao.observeBodyWeights(), BodyMeasurementRepository::toHistory);
    }

    public void recordBodyWeight(long weightGrams, LocalDate localDate, @Nullable String notes,
                                 Consumer<String> onSuccess, Consumer<Throwable> onError) {
        List<BodyWeightRules.Error> errors = BodyWeightRules.validate(weightGrams, localDate, notes);
        if (!errors.isEmpty()) {
            executors.mainThread().execute(() -> onError.accept(
                    new IllegalArgumentException("Invalid body weight entry: " + errors)));
            return;
        }
        String normalizedNotes = BodyWeightRules.normalizeNotes(notes);
        String isoDate = localDate.toString();
        executors.runOnDisk(() -> {
            String ownerId = users.requireCurrentUserId();
            long now = clock.millis();
            String measurementId = ids.newId();
            String valueId = ids.newId();

            BodyMeasurementEntity measurement = new BodyMeasurementEntity();
            measurement.id = measurementId;
            measurement.ownerUserId = ownerId;
            measurement.measuredAt = now;
            measurement.localDate = isoDate;
            measurement.source = BodyWeightRules.SOURCE_MANUAL;
            measurement.notes = normalizedNotes;
            measurement.createdAt = now;
            measurement.updatedAt = now;
            measurement.syncStatus = SyncStatus.PENDING;

            BodyMetricValueEntity value = new BodyMetricValueEntity();
            value.id = valueId;
            value.measurementId = measurementId;
            value.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
            value.value = (double) weightGrams;

            database.runInTransaction(() -> {
                dao.insertDefinitionIfAbsent(BodyMetricDefinitionEntity.bodyWeight());
                dao.insertMeasurement(measurement);
                dao.insertMetricValue(value);
            });
            return measurementId;
        }, onSuccess, onError);
    }

    public void updateBodyWeight(String measurementId, long weightGrams, LocalDate localDate,
                                 @Nullable String notes, Runnable onSuccess,
                                 Consumer<Throwable> onError) {
        if (measurementId == null || measurementId.trim().isEmpty()) {
            executors.mainThread().execute(() -> onError.accept(
                    new IllegalArgumentException("measurementId is required")));
            return;
        }
        List<BodyWeightRules.Error> errors = BodyWeightRules.validate(weightGrams, localDate, notes);
        if (!errors.isEmpty()) {
            executors.mainThread().execute(() -> onError.accept(
                    new IllegalArgumentException("Invalid body weight update: " + errors)));
            return;
        }
        String normalizedNotes = BodyWeightRules.normalizeNotes(notes);
        String isoDate = localDate.toString();
        executors.runOnDisk(() -> {
            long now = clock.millis();
            database.runInTransaction(() -> {
                int updatedHeader = dao.updateMeasurement(
                        measurementId, isoDate, normalizedNotes, now, SyncStatus.PENDING);
                int updatedValue = dao.updateMetricValue(
                        measurementId, BodyMetricDefinitionEntity.BODY_WEIGHT_ID, (double) weightGrams);
                if (updatedHeader == 0 || updatedValue == 0) {
                    throw new IllegalStateException(
                            new MeasurementNotFoundException(measurementId));
                }
            });
            return null;
        }, ignored -> onSuccess.run(), error -> onError.accept(unwrap(error)));
    }

    public void deleteMeasurement(String measurementId, Runnable onSuccess,
                                  Consumer<Throwable> onError) {
        if (measurementId == null || measurementId.trim().isEmpty()) {
            executors.mainThread().execute(() -> onError.accept(
                    new IllegalArgumentException("measurementId is required")));
            return;
        }
        executors.runOnDisk(() -> {
            long now = clock.millis();
            int deleted = dao.softDelete(measurementId, now, SyncStatus.PENDING);
            if (deleted == 0) {
                throw new MeasurementNotFoundException(measurementId);
            }
            return null;
        }, ignored -> onSuccess.run(), onError);
    }

    private static Throwable unwrap(Throwable error) {
        if (error instanceof IllegalStateException
                && error.getCause() instanceof MeasurementNotFoundException cause) {
            return cause;
        }
        return error;
    }

    private static BodyWeightHistory toHistory(List<BodyWeightRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return BodyWeightHistory.empty();
        }
        List<BodyWeightEntry> entries = new ArrayList<>(rows.size());
        for (BodyWeightRow row : rows) {
            long grams = Math.round(row.value);
            entries.add(new BodyWeightEntry(
                    row.id, grams, LocalDate.parse(row.localDate), row.measuredAt, row.notes));
        }
        return new BodyWeightHistory(entries);
    }
}
