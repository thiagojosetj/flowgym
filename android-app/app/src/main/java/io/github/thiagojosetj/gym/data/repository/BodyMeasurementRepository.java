package io.github.thiagojosetj.gym.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.dao.BodyMeasurementDao;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.data.local.row.BodyMetricValueRow;
import io.github.thiagojosetj.gym.data.local.row.BodyWeightRow;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceRules;
import io.github.thiagojosetj.gym.domain.body.BodyWeightEntry;
import io.github.thiagojosetj.gym.domain.body.BodyWeightHistory;
import io.github.thiagojosetj.gym.domain.body.BodyWeightRules;
import io.github.thiagojosetj.gym.domain.model.Weight;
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
        for (BodyMetricDefinitionEntity definition : BodyMetricDefinitionEntity.allBundled()) {
            dao.insertDefinitionIfAbsent(definition);
        }
    }

    public LiveData<BodyWeightHistory> observeBodyWeightHistory() {
        return Transformations.switchMap(dao.observeBodyWeights(), rows -> {
            MutableLiveData<BodyWeightHistory> result = new MutableLiveData<>();
            executors.runOnDisk(
                    () -> toHistory(rows, dao.findExtraMetricValuesForCurrentUser()),
                    result::setValue,
                    error -> result.setValue(BodyWeightHistory.empty()));
            return result;
        });
    }

    public void recordBodyWeight(long weightGrams, LocalDate localDate, @Nullable String notes,
                                 Consumer<String> onSuccess, Consumer<Throwable> onError) {
        recordBodyWeight(weightGrams, localDate, notes, null, onSuccess, onError);
    }

    public void recordBodyWeight(long weightGrams, LocalDate localDate, @Nullable String notes,
                                 @Nullable Map<BioimpedanceMetric, Double> bioimpedance,
                                 Consumer<String> onSuccess, Consumer<Throwable> onError) {
        List<BodyWeightRules.Error> errors = BodyWeightRules.validate(weightGrams, localDate, notes);
        Map<BioimpedanceMetric, Boolean> bioErrors = BioimpedanceRules.validateInvalid(bioimpedance);
        if (!errors.isEmpty() || !bioErrors.isEmpty()) {
            executors.mainThread().execute(() -> onError.accept(
                    new IllegalArgumentException("Invalid body measurement entry")));
            return;
        }
        String normalizedNotes = BodyWeightRules.normalizeNotes(notes);
        String isoDate = localDate.toString();
        Map<BioimpedanceMetric, Double> cleanBio = copyValidBio(bioimpedance);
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

            BodyMetricValueEntity weightValue = new BodyMetricValueEntity();
            weightValue.id = valueId;
            weightValue.measurementId = measurementId;
            weightValue.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
            weightValue.value = (double) weightGrams;

            List<BodyMetricValueEntity> extraValues = toBioValueEntities(measurementId, cleanBio);

            database.runInTransaction(() -> {
                ensureDefinitions();
                dao.insertMeasurement(measurement);
                dao.insertMetricValue(weightValue);
                for (BodyMetricValueEntity extra : extraValues) {
                    dao.insertMetricValue(extra);
                }
            });
            return measurementId;
        }, onSuccess, onError);
    }

    public void updateBodyWeight(String measurementId, long weightGrams, LocalDate localDate,
                                 @Nullable String notes, Runnable onSuccess,
                                 Consumer<Throwable> onError) {
        updateBodyWeight(measurementId, weightGrams, localDate, notes, null, onSuccess, onError);
    }

    public void updateBodyWeight(String measurementId, long weightGrams, LocalDate localDate,
                                 @Nullable String notes,
                                 @Nullable Map<BioimpedanceMetric, Double> bioimpedance,
                                 Runnable onSuccess, Consumer<Throwable> onError) {
        if (measurementId == null || measurementId.trim().isEmpty()) {
            executors.mainThread().execute(() -> onError.accept(
                    new IllegalArgumentException("measurementId is required")));
            return;
        }
        List<BodyWeightRules.Error> errors = BodyWeightRules.validate(weightGrams, localDate, notes);
        Map<BioimpedanceMetric, Boolean> bioErrors = BioimpedanceRules.validateInvalid(bioimpedance);
        if (!errors.isEmpty() || !bioErrors.isEmpty()) {
            executors.mainThread().execute(() -> onError.accept(
                    new IllegalArgumentException("Invalid body measurement update")));
            return;
        }
        String normalizedNotes = BodyWeightRules.normalizeNotes(notes);
        String isoDate = localDate.toString();
        Map<BioimpedanceMetric, Double> cleanBio = copyValidBio(bioimpedance);
        executors.runOnDisk(() -> {
            long now = clock.millis();
            List<BodyMetricValueEntity> extraValues = toBioValueEntities(measurementId, cleanBio);
            database.runInTransaction(() -> {
                ensureDefinitions();
                int updatedHeader = dao.updateMeasurement(
                        measurementId, isoDate, normalizedNotes, now, SyncStatus.PENDING);
                if (updatedHeader == 0) {
                    throw new IllegalStateException(
                            new MeasurementNotFoundException(measurementId));
                }
                int updatedValue = dao.updateMetricValue(
                        measurementId, BodyMetricDefinitionEntity.BODY_WEIGHT_ID, (double) weightGrams);
                if (updatedValue == 0) {
                    throw new IllegalStateException(
                            new MeasurementNotFoundException(measurementId));
                }
                dao.deleteExtraMetricValues(measurementId, BodyMetricDefinitionEntity.BODY_WEIGHT_ID);
                for (BodyMetricValueEntity extra : extraValues) {
                    dao.insertMetricValue(extra);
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

    private static Map<BioimpedanceMetric, Double> copyValidBio(
            @Nullable Map<BioimpedanceMetric, Double> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyMap();
        }
        EnumMap<BioimpedanceMetric, Double> copy = new EnumMap<>(BioimpedanceMetric.class);
        for (Map.Entry<BioimpedanceMetric, Double> entry : source.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                copy.put(entry.getKey(), entry.getValue());
            }
        }
        return copy;
    }

    private List<BodyMetricValueEntity> toBioValueEntities(
            String measurementId, Map<BioimpedanceMetric, Double> values) {
        if (values.isEmpty()) {
            return Collections.emptyList();
        }
        List<BodyMetricValueEntity> list = new ArrayList<>(values.size());
        for (Map.Entry<BioimpedanceMetric, Double> entry : values.entrySet()) {
            BodyMetricValueEntity entity = new BodyMetricValueEntity();
            entity.id = ids.newId();
            entity.measurementId = measurementId;
            entity.metricId = BodyMetricDefinitionEntity.idFor(entry.getKey());
            entity.value = entry.getValue();
            list.add(entity);
        }
        return list;
    }

    private static BodyWeightHistory toHistory(List<BodyWeightRow> rows,
                                               @Nullable List<BodyMetricValueRow> extraRows) {
        if (rows == null || rows.isEmpty()) {
            return BodyWeightHistory.empty();
        }
        Map<String, EnumMap<BioimpedanceMetric, Double>> bioByMeasurement = new HashMap<>();
        if (extraRows != null) {
            for (BodyMetricValueRow extra : extraRows) {
                BioimpedanceMetric metric = BioimpedanceMetric.fromCode(extra.metricCode);
                if (metric == null || !BioimpedanceRules.isValid(metric, extra.value)) {
                    continue;
                }
                bioByMeasurement
                        .computeIfAbsent(extra.measurementId, k -> new EnumMap<>(BioimpedanceMetric.class))
                        .put(metric, extra.value);
            }
        }
        List<BodyWeightEntry> entries = new ArrayList<>(rows.size());
        for (BodyWeightRow row : rows) {
            if (row == null || row.localDate == null || !Double.isFinite(row.value)) {
                continue;
            }
            long grams = Math.round(row.value);
            if (grams <= 0L || grams > Weight.MAX_ABS_GRAMS) {
                continue;
            }
            try {
                entries.add(new BodyWeightEntry(
                        row.id,
                        grams,
                        LocalDate.parse(row.localDate),
                        row.measuredAt,
                        row.notes,
                        bioByMeasurement.get(row.id)));
            } catch (IllegalArgumentException | DateTimeParseException ignored) {
                // Skip corrupt row rather than wiping the user's entire body-weight history.
            }
        }
        return new BodyWeightHistory(entries);
    }
}
