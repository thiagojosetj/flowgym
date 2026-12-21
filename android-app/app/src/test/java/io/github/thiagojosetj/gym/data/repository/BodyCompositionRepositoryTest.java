package io.github.thiagojosetj.gym.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.domain.model.Weight;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class BodyCompositionRepositoryTest {
    @Rule public InstantTaskExecutorRule instant = new InstantTaskExecutorRule();
    private AppDatabase db;
    private AppContainer app;
    private BodyCompositionRepository repository;

    @Before public void setUp() {
        db = TestContainers.inMemoryDatabase();
        app = TestContainers.create(db);
        app.start();
        repository = new BodyCompositionRepository(db, app.users, app.executors, app.clock,
                () -> ZoneId.of("America/Sao_Paulo"), app.ids);
    }

    @After public void tearDown() { db.close(); }

    private void fail(Throwable error) { throw new AssertionError(error); }

    @Test public void compositionSharesWeightAndDeletesOnlyItsOwnMeasurements() throws Exception {
        app.bodyWeights.add(Weight.ofGrams(70_000), () -> {}, this::fail);
        String weightId = LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().get(0).id();
        Map<String, Long> values = new LinkedHashMap<>();
        values.put("WEIGHT", 72_345L);
        values.put("FAT_PERCENT", 2150L);
        repository.add(values, () -> {}, this::fail);
        BodyCompositionRepository.History history = LiveDataTestUtil.getOrAwaitValue(repository.observe());
        assertEquals(1, history.entries().size());
        assertEquals(values, history.entries().get(0).values());
        assertEquals(-10800, history.entries().get(0).offsetSeconds());
        assertEquals(2, LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().size());
        String id = history.entries().get(0).id();
        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().stream()
                .anyMatch(entry -> id.equals(entry.id()) && !entry.standalone()));
        app.bodyWeights.delete(id, () -> {}, this::fail);
        assertEquals(values, LiveDataTestUtil.getOrAwaitValue(repository.observe()).entries().get(0).values());
        repository.delete(weightId, () -> {}, this::fail);
        assertEquals(2, LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().size());
        db.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = 'other' WHERE meta_key = 'current_user_id'");
        repository.delete(id, () -> {}, this::fail);
        assertTrue(LiveDataTestUtil.getOrAwaitValue(repository.observe()).entries().isEmpty());
        db.getOpenHelper().getWritableDatabase().execSQL(
                "UPDATE app_metadata SET meta_value = (SELECT owner_user_id FROM body_measurement LIMIT 1)"
                        + " WHERE meta_key = 'current_user_id'");
        assertEquals(1, LiveDataTestUtil.getOrAwaitValue(repository.observe()).entries().size());
        repository.delete(id, () -> {}, this::fail);
        assertTrue(LiveDataTestUtil.getOrAwaitValue(repository.observe()).entries().isEmpty());
        assertEquals(1, LiveDataTestUtil.getOrAwaitValue(app.bodyWeights.observe()).entries().size());
    }

    @Test public void invalidValuesAreRejectedAndCorruptRowsCounted() throws Exception {
        AtomicReference<Throwable> error = new AtomicReference<>();
        repository.add(java.util.Collections.singletonMap("FAT_PERCENT", 10001L),
                () -> { throw new AssertionError(); }, error::set);
        assertNotNull(error.get());
        repository.add(java.util.Collections.singletonMap("WEIGHT", 72000L), () -> {}, this::fail);
        db.getOpenHelper().getWritableDatabase().execSQL("UPDATE body_metric_value SET value = 1.5");
        BodyCompositionRepository.History history = LiveDataTestUtil.getOrAwaitValue(repository.observe());
        assertTrue(history.entries().isEmpty());
        assertEquals(1, history.invalidCount());
    }
}
