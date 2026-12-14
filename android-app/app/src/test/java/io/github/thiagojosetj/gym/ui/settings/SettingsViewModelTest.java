package io.github.thiagojosetj.gym.ui.settings;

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

import java.io.ByteArrayOutputStream;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.prefs.SecureTokenStore.AuthSession;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient;
import io.github.thiagojosetj.gym.data.remote.HttpTransport.HttpResponse;
import io.github.thiagojosetj.gym.data.repository.AccountRepository;
import io.github.thiagojosetj.gym.data.repository.ExportRepository;
import io.github.thiagojosetj.gym.data.seed.CatalogSeeder;
import io.github.thiagojosetj.gym.data.sync.SyncEngine;
import io.github.thiagojosetj.gym.domain.export.UserDataExport;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;
import io.github.thiagojosetj.gym.testutil.TestContainers;
import io.github.thiagojosetj.gym.testutil.TestGymApplication;

@RunWith(AndroidJUnit4.class)
@Config(application = TestGymApplication.class, qualifiers = "pt-rBR-w411dp-h891dp")
public class SettingsViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    private AppDatabase database;
    private AppContainer app;
    private List<Runnable> queue;
    private SettingsViewModel viewModel;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = TestContainers.inMemoryDatabase(context);
        app = TestContainers.create(context, database);
        app.start();
        String userId = app.users.ensureCurrentUser();
        app.tokenStore.save(new AuthSession(
                userId,
                "athlete@flowgym.app",
                "Thiago",
                "acc-1",
                "expired-ref",
                TestContainers.FIXED_CLOCK.millis() + 120_000L,
                "Pixel",
                "https://api.flowgym.app"));

        queue = new ArrayList<>();
        AppExecutors queuedExecutors = new AppExecutors(queue::add, Runnable::run);
        FlowGymApiClient apiClient = new FlowGymApiClient(
                req -> new HttpResponse(401, "{\"code\":\"UNAUTHORIZED\"}"));
        CatalogSeeder seeder = new CatalogSeeder(
                database,
                () -> context.getAssets().open(CatalogSeeder.ASSET_PATH),
                TestContainers.FIXED_CLOCK);
        SyncEngine syncEngine = new SyncEngine(
                database, app.tokenStore, apiClient, seeder, TestContainers.FIXED_CLOCK, app.ids);
        AccountRepository queuedAccount = new AccountRepository(
                database, app.tokenStore, apiClient, syncEngine, app.syncScheduler,
                queuedExecutors, TestContainers.FIXED_CLOCK, app.ids);
        ExportRepository queuedExport = new ExportRepository(
                database, app.users, queuedExecutors, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC);
        viewModel = new SettingsViewModel(
                app.settings,
                new RoutineReminderScheduler(
                        database, TestContainers.FIXED_CLOCK, () -> ZoneOffset.UTC,
                        queuedExecutors, RoutineReminderScheduler.noOpGateway()),
                queuedAccount,
                queuedExport);
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void ignoresConcurrentAccountOperationsUntilFirstFinishes() {
        List<Event<String>> feedback = new ArrayList<>();
        viewModel.feedback().observeForever(feedback::add);

        // First syncNow queues work; double-tap syncNow and logout while busy are ignored.
        viewModel.syncNow("Sincronizado", "Sessão expirada");
        viewModel.syncNow("Sincronizado", "Sessão expirada");
        viewModel.logout(true, "Saiu");
        assertEquals(1, queue.size());

        // Finishing the first task releases the lock and allows the next operation.
        queue.remove(0).run();
        assertEquals(1, feedback.size());
        assertEquals("Sessão expirada", feedback.get(0).peek());

        viewModel.syncNow("Sincronizado", "Sessão expirada");
        assertEquals(1, queue.size());
    }

    @Test
    public void ignoresConcurrentBackupImportAndExportUntilFirstFinishes() {
        List<Event<String>> feedback = new ArrayList<>();
        viewModel.feedback().observeForever(feedback::add);

        UserDataExport backup = new UserDataExport(
                UserDataExport.SCHEMA_VERSION,
                TestContainers.FIXED_CLOCK.millis(),
                "2026-09-21",
                WeightUnit.KILOGRAM,
                null,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList());

        viewModel.importJsonBackup(backup, r -> "Importados " + r.totalImported(), "Erro import");
        viewModel.importJsonBackup(backup, r -> "Importados " + r.totalImported(), "Erro import");
        viewModel.exportJson(ByteArrayOutputStream::new, s -> "Exportado", "Erro export");
        assertEquals(1, queue.size());

        queue.remove(0).run();
        assertEquals(1, feedback.size());
        assertTrue(feedback.get(0).peek().contains("Importados"));

        viewModel.exportJson(ByteArrayOutputStream::new, s -> "Exportado", "Erro export");
        assertEquals(1, queue.size());
    }
}
