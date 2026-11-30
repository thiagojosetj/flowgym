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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.local.entity.AppMetadataEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMeasurementEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricDefinitionEntity;
import io.github.thiagojosetj.gym.data.local.entity.BodyMetricValueEntity;
import io.github.thiagojosetj.gym.data.local.entity.SyncStatus;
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
