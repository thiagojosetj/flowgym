package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.database.Cursor;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.domain.progress.BodyWeightEntry;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class BodyWeightRepositoryTest {
    @Rule public InstantTaskExecutorRule instant = new InstantTaskExecutorRule();
    private AppDatabase database;
    private AppContainer app;

    @Before public void setUp() {
        database = TestContainers.inMemoryDatabase();
        app = TestContainers.create(database);
        app.start();
    }

    @After public void tearDown() {
        database.close();
    }

    @Test public void rejectsNonPositiveWeights() {
        AtomicReference<Throwable> error = new AtomicReference<>();
        app.bodyWeights.add(Weight.ofGrams(0), () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        error.set(null);
        app.bodyWeights.add(Weight.ofGrams(-1), () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        try (Cursor c = database.getOpenHelper().getReadableDatabase()
                .query("SELECT COUNT(*) FROM body_measurement")) {
            assertTrue(c.moveToFirst());
            assertEquals(0, c.getInt(0));
        }
    }

    @Test public void weightIsExactAndOnlyItsOwnerCanSeeOrDeleteIt() throws Exception {
        app.bodyWeights.add(Weight.ofGrams(72_345), () -> {}, error -> { throw new AssertionError(error); });
        List<BodyWeightEntry> entries = LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries();
        assertEquals(1, entries.size());
        assertEquals(72_345, entries.get(0).weight().grams());
        String id = entries.get(0).id();
        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = 'other-user' WHERE meta_key = 'current_user_id'");
        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().isEmpty());
        app.bodyWeights.delete(id, () -> {}, error -> { throw new AssertionError(error); });
        database.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = (SELECT owner_user_id FROM body_measurement LIMIT 1)"
                        + " WHERE meta_key = 'current_user_id'");
        assertEquals(1, LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().size());
        app.bodyWeights.delete(id, () -> {}, error -> { throw new AssertionError(error); });
        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().isEmpty());
    }

    @Test public void recordsLocalOffsetAndCountsInvalidValues() throws Exception {
        BodyWeightRepository repository = new BodyWeightRepository(database, app.users, app.executors,
                app.clock, () -> ZoneId.of("America/Sao_Paulo"), app.ids);
        repository.add(Weight.ofGrams(72_345), () -> {}, error -> { throw new AssertionError(error); });
        BodyWeightRepository.History history = LiveDataTestUtil.getOrAwaitValue(repository.observe());
        assertEquals(-10_800, history.entries().get(0).offsetSeconds());
        assertEquals("2026-09-21", history.entries().get(0).localDate());
        database.getOpenHelper().getWritableDatabase().execSQL("UPDATE body_metric_value SET value = 123.5");
        history = LiveDataTestUtil.getOrAwaitValue(repository.observe());
        assertTrue(history.entries().isEmpty());
        assertEquals(1, history.invalidCount());
    }
}
