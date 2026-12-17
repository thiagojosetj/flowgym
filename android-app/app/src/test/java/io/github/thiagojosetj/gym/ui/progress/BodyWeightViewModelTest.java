package io.github.thiagojosetj.gym.ui.progress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.BodyMeasurementRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.testutil.LiveDataTestUtil;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class BodyWeightViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private BodyWeightViewModel viewModel;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();
        queue = new ArrayList<>();
        AppExecutors queuedExecutors = new AppExecutors(queue::add, Runnable::run);
        BodyMeasurementRepository queuedRepo = new BodyMeasurementRepository(
                database, app.users, queuedExecutors, TestContainers.FIXED_CLOCK, app.ids);
        SettingsRepository settings = new SettingsRepository(
                database.userSettingDao(), app.users, app.executors, TestContainers.FIXED_CLOCK);
        viewModel = new BodyWeightViewModel(
                queuedRepo, settings, TestContainers.FIXED_CLOCK, ZoneOffset.UTC);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void ignoresConcurrentMutationsUntilFirstCompletesAndReleasesAfterFailure() throws Exception {
        List<Event<BodyWeightViewModel.Message>> messages = new ArrayList<>();
        viewModel.messages().observeForever(messages::add);

        LocalDate today = viewModel.today();

        // Double-tap record and concurrent delete are ignored while the first mutation is in flight.
        viewModel.record(80_000L, today, "Manhã");
        viewModel.record(81_000L, today, "Duplicado");
        viewModel.delete("missing-id");
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, messages.size());
        assertEquals(BodyWeightViewModel.Message.SAVED, messages.get(0).peek());

        // Retrieve saved id from the live history so update/delete target a real entry.
        String entryId = LiveDataTestUtil.getOrAwaitValue(app.bodyMeasurements.observeBodyWeightHistory())
                .entriesNewestFirst().get(0).id();

        // A failing mutation must release the lock so a subsequent valid mutation proceeds.
        viewModel.update("non-existent-id", 82_000L, today, null);
        viewModel.delete(entryId);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(2, messages.size());
        assertEquals(BodyWeightViewModel.Message.FAILED, messages.get(1).peek());

        viewModel.update(entryId, 82_500L, today, "Ajustado");
        viewModel.delete(entryId);
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(3, messages.size());
        assertEquals(BodyWeightViewModel.Message.UPDATED, messages.get(2).peek());

        viewModel.delete(entryId);
        assertEquals(1, queue.size());
        queue.remove(0).run();
        assertEquals(4, messages.size());
        assertEquals(BodyWeightViewModel.Message.DELETED, messages.get(3).peek());
        assertTrue(LiveDataTestUtil.getOrAwaitValue(app.bodyMeasurements.observeBodyWeightHistory())
                .entriesNewestFirst().isEmpty());
    }
}
