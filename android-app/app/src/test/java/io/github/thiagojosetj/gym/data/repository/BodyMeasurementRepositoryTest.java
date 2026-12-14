package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.database.Cursor;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
import io.github.thiagojosetj.gym.domain.body.BioimpedanceMetric;
import io.github.thiagojosetj.gym.domain.body.BodyWeightHistory;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.MutableClock;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class BodyMeasurementRepositoryTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private MutableClock clock;
    private AppContainer app;

    @Before
    public void setUp() {
        database = TestContainers.inMemoryDatabase();
        clock = new MutableClock(TestContainers.FIXED_CLOCK.instant());
        app = TestContainers.create(ApplicationProvider.getApplicationContext(), database, clock);
        app.start();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void recordsAndObservesBodyWeightChronologicallyWithPendingSyncStatus() throws Exception {
        String secondId = record(79_500L, LocalDate.of(2026, 9, 21), "  pós-treino  ");
        clock.advance(Duration.ofHours(2));
        String firstId = record(80_000L, LocalDate.of(2026, 9, 19), "   ");

        BodyWeightHistory history = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());

        assertEquals(2, history.size());
        assertEquals(firstId, history.entriesChronological().get(0).id());
        assertEquals(80_000L, history.entriesChronological().get(0).weightGrams());
        assertNull(history.entriesChronological().get(0).notes());
        assertEquals(secondId, history.entriesChronological().get(1).id());
        assertEquals("pós-treino", history.entriesChronological().get(1).notes());
        assertEquals("PENDING", string("SELECT sync_status FROM body_measurement WHERE id = '" + firstId + "'"));
    }

    @Test
    public void updatesWeightDateAndNotesAndClearsBlankNotes() throws Exception {
        String id = record(80_000L, LocalDate.of(2026, 9, 21), "em jejum");
        clock.advance(Duration.ofMinutes(5));

        AtomicBoolean updated = new AtomicBoolean(false);
        app.bodyMeasurements.updateBodyWeight(id, 78_250L, LocalDate.of(2026, 9, 22), "   ",
                () -> updated.set(true), BodyMeasurementRepositoryTest::rethrow);
        assertTrue(updated.get());

        BodyWeightHistory history = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertEquals(1, history.size());
        assertEquals(78_250L, history.latest().weightGrams());
        assertEquals(LocalDate.of(2026, 9, 22), history.latest().localDate());
        assertNull(history.latest().notes());
        assertEquals("PENDING", string("SELECT sync_status FROM body_measurement WHERE id = '" + id + "'"));
    }

    @Test
    public void softDeleteHidesMeasurementAndSecondDeleteRefusesWithoutMovingTombstone() throws Exception {
        String id = record(80_000L, LocalDate.of(2026, 9, 21), null);
        long firstDeleteTime = clock.millis() + 1_000L;
        clock.advance(Duration.ofSeconds(1));

        AtomicBoolean deleted = new AtomicBoolean(false);
        app.bodyMeasurements.deleteMeasurement(id, () -> deleted.set(true),
                BodyMeasurementRepositoryTest::rethrow);
        assertTrue(deleted.get());

        BodyWeightHistory history = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertTrue(history.isEmpty());
        assertEquals(firstDeleteTime,
                longValue("SELECT deleted_at FROM body_measurement WHERE id = '" + id + "'"));

        clock.advance(Duration.ofMinutes(10));
        AtomicReference<Throwable> secondError = new AtomicReference<>();
        app.bodyMeasurements.deleteMeasurement(id,
                () -> { throw new AssertionError("second delete must not succeed"); },
                secondError::set);
        assertNotNull(secondError.get());
        assertEquals(firstDeleteTime,
                longValue("SELECT deleted_at FROM body_measurement WHERE id = '" + id + "'"));
    }

    @Test
    public void rejectsInvalidInputWithoutWritingAnything() {
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.bodyMeasurements.recordBodyWeight(19_000L, LocalDate.of(2026, 9, 21), null,
                id -> { throw new AssertionError("invalid weight must not persist"); },
                error::set);

        assertNotNull(error.get());
        assertEquals(0L, longValue("SELECT COUNT(*) FROM body_measurement"));
    }

    @Test
    public void isolatesBodyWeightsToCurrentUser() throws Exception {
        String mine = record(80_000L, LocalDate.of(2026, 9, 21), null);

        BodyMeasurementEntity other = new BodyMeasurementEntity();
        other.id = "other-bm";
        other.ownerUserId = "other-user";
        other.measuredAt = clock.millis();
        other.localDate = "2026-09-21";
        other.createdAt = clock.millis();
        other.updatedAt = clock.millis();
        other.syncStatus = SyncStatus.SYNCED;
        database.bodyMeasurementDao().insertMeasurement(other);

        BodyMetricValueEntity otherVal = new BodyMetricValueEntity();
        otherVal.id = "other-bmv";
        otherVal.measurementId = "other-bm";
        otherVal.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
        otherVal.value = 99_000.0;
        database.bodyMeasurementDao().insertMetricValue(otherVal);

        // Verify current user only sees their own row, and cannot delete the other user's row.
        BodyWeightHistory history = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertEquals(1, history.size());
        assertEquals(mine, history.latest().id());

        AtomicReference<Throwable> deleteError = new AtomicReference<>();
        app.bodyMeasurements.deleteMeasurement("other-bm",
                () -> { throw new AssertionError("cannot delete another user's measurement"); },
                deleteError::set);
        assertNotNull(deleteError.get());

        // Switching current_user_id automatically exposes the other user's row via CURRENT_USER_ID_SQL.
        database.metadataDao().put(new AppMetadataEntity(AppMetadataEntity.KEY_CURRENT_USER_ID, "other-user"));
        BodyWeightHistory otherHistory = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertEquals(1, otherHistory.size());
        assertEquals("other-bm", otherHistory.latest().id());
    }

    @Test
    public void recordBodyWeightWithBioimpedancePersistsAndRestoresAllMetrics() throws Exception {
        LocalDate date = LocalDate.of(2026, 9, 21);
        Map<BioimpedanceMetric, Double> bio = new EnumMap<>(BioimpedanceMetric.class);
        bio.put(BioimpedanceMetric.BODY_FAT_PERCENT, 17.2);
        bio.put(BioimpedanceMetric.MUSCLE_MASS_GRAMS, 36_500.0);
        bio.put(BioimpedanceMetric.WATER_PERCENT, 59.0);
        bio.put(BioimpedanceMetric.VISCERAL_FAT, 6.0);

        AtomicReference<String> id = new AtomicReference<>();
        app.bodyMeasurements.recordBodyWeight(80_000L, date, "com bio", bio,
                id::set, BodyMeasurementRepositoryTest::rethrow);
        assertNotNull(id.get());

        BodyWeightHistory history = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertEquals(1, history.size());
        assertTrue(history.latest().hasBioimpedance());
        assertEquals(17.2, history.latest().bioimpedance().get(BioimpedanceMetric.BODY_FAT_PERCENT), 0.001);
        assertEquals(36_500.0, history.latest().bioimpedance().get(BioimpedanceMetric.MUSCLE_MASS_GRAMS), 0.1);
        assertEquals(59.0, history.latest().bioimpedance().get(BioimpedanceMetric.WATER_PERCENT), 0.001);
        assertEquals(6.0, history.latest().bioimpedance().get(BioimpedanceMetric.VISCERAL_FAT), 0.001);
    }

    @Test
    public void updateBodyWeightCanReplaceAndClearBioimpedanceMetrics() throws Exception {
        LocalDate date = LocalDate.of(2026, 9, 21);
        Map<BioimpedanceMetric, Double> initial = new EnumMap<>(BioimpedanceMetric.class);
        initial.put(BioimpedanceMetric.BODY_FAT_PERCENT, 20.0);
        initial.put(BioimpedanceMetric.FAT_MASS_GRAMS, 16_000.0);

        AtomicReference<String> id = new AtomicReference<>();
        app.bodyMeasurements.recordBodyWeight(80_000L, date, null, initial,
                id::set, BodyMeasurementRepositoryTest::rethrow);
        assertNotNull(id.get());

        Map<BioimpedanceMetric, Double> updated = new EnumMap<>(BioimpedanceMetric.class);
        updated.put(BioimpedanceMetric.LEAN_MASS_GRAMS, 64_500.0);
        AtomicBoolean done = new AtomicBoolean();
        app.bodyMeasurements.updateBodyWeight(id.get(), 80_200L, date, null, updated,
                () -> done.set(true), BodyMeasurementRepositoryTest::rethrow);
        assertTrue(done.get());

        BodyWeightHistory afterReplace = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertEquals(1, afterReplace.latest().bioimpedance().size());
        assertNull(afterReplace.latest().bioimpedance().get(BioimpedanceMetric.BODY_FAT_PERCENT));
        assertEquals(64_500.0,
                afterReplace.latest().bioimpedance().get(BioimpedanceMetric.LEAN_MASS_GRAMS), 0.1);

        // Passing empty map clears extra bioimpedance rows while retaining body weight.
        done.set(false);
        app.bodyMeasurements.updateBodyWeight(id.get(), 80_200L, date, null,
                new EnumMap<>(BioimpedanceMetric.class), () -> done.set(true),
                BodyMeasurementRepositoryTest::rethrow);
        assertTrue(done.get());

        BodyWeightHistory afterClear = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertTrue(afterClear.latest().bioimpedance().isEmpty());
        assertEquals(80_200L, afterClear.latest().weightGrams());
    }

    @Test
    public void corruptRowsAreSkippedWithoutWipingValidBodyWeightHistory() throws Exception {
        String validId = record(80_000L, LocalDate.of(2026, 9, 21), "valida");
        String ownerId = app.users.requireCurrentUserId();
        long now = clock.millis();

        insertRawMeasurement(ownerId, "bad-date", "not-a-date", 79_000.0, now);
        insertRawMeasurement(ownerId, "bad-zero", "2026-09-20", 0.0, now);
        insertRawMeasurement(ownerId, "bad-over-max", "2026-09-19", 1_500_000.0, now);

        BodyWeightHistory history = LiveDataTestUtil.getOrAwaitValue(
                app.bodyMeasurements.observeBodyWeightHistory());
        assertEquals(1, history.size());
        assertEquals(validId, history.latest().id());
        assertEquals(80_000L, history.latest().weight().grams());
    }

    private void insertRawMeasurement(String ownerId, String id, String localDate,
                                      double weightValue, long now) {
        BodyMeasurementEntity m = new BodyMeasurementEntity();
        m.id = id;
        m.ownerUserId = ownerId;
        m.measuredAt = now;
        m.localDate = localDate;
        m.createdAt = now;
        m.updatedAt = now;
        m.syncStatus = SyncStatus.SYNCED;
        database.bodyMeasurementDao().insertMeasurement(m);

        BodyMetricValueEntity v = new BodyMetricValueEntity();
        v.id = id + "-val";
        v.measurementId = id;
        v.metricId = BodyMetricDefinitionEntity.BODY_WEIGHT_ID;
        v.value = weightValue;
        database.bodyMeasurementDao().insertMetricValue(v);
    }

    private String record(long grams, LocalDate date, String notes) {
        AtomicReference<String> id = new AtomicReference<>();
        app.bodyMeasurements.recordBodyWeight(grams, date, notes, id::set,
                BodyMeasurementRepositoryTest::rethrow);
        assertNotNull(id.get());
        return id.get();
    }

    private String string(String sql) {
        try (Cursor c = database.getOpenHelper().getReadableDatabase().query(sql)) {
            assertTrue(c.moveToFirst());
            return c.getString(0);
        }
    }

    private long longValue(String sql) {
        try (Cursor c = database.getOpenHelper().getReadableDatabase().query(sql)) {
            assertTrue(c.moveToFirst());
            return c.getLong(0);
        }
    }

    private static void rethrow(Throwable error) {
        throw new AssertionError(error);
    }
}
