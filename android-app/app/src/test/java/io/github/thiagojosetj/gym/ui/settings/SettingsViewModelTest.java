package io.github.thiagojosetj.gym.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayDeque;
import java.util.Queue;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.core.AppExecutors;
import io.github.thiagojosetj.gym.data.local.AppDatabase;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.testutil.TestContainers;

@RunWith(AndroidJUnit4.class)
public class SettingsViewModelTest {
    @Rule public InstantTaskExecutorRule instant = new InstantTaskExecutorRule();
    private AppDatabase db;
    private AppContainer app;
    private final Queue<Runnable> callbacks = new ArrayDeque<>();
    private SettingsViewModel vm;

    @Before public void setUp() {
        db = TestContainers.inMemoryDatabase();
        app = TestContainers.create(db);
        app.start();
        vm = new SettingsViewModel(new SettingsRepository(db.userSettingDao(), app.users,
                new AppExecutors(Runnable::run, callbacks::add), app.clock));
        vm.settings().observeForever(ignored -> { });
        db.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_pounds BEFORE INSERT ON user_setting "
                + "WHEN NEW.value = 'POUND' BEGIN SELECT RAISE(FAIL, 'test'); END");
    }

    @After public void tearDown() { db.close(); }

    private void drain() {
        while (!callbacks.isEmpty()) callbacks.remove().run();
    }

    @Test public void anOldFailureDoesNotRollBackANewerChoice() {
        vm.setWeightUnit(WeightUnit.POUND);
        vm.setWeightUnit(WeightUnit.KILOGRAM);
        drain();
        assertNull(vm.failures(SettingsViewModel.Field.UNIT).getValue());
        assertEquals(WeightUnit.KILOGRAM, vm.settings().getValue().weightUnit());
    }

    @Test public void invalidDraftSupersedesBothDelayedAndUndeliveredRestFailures() {
        db.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_rest BEFORE INSERT ON user_setting "
                + "WHEN NEW.setting_key = 'rest_default_seconds' BEGIN SELECT RAISE(FAIL, 'test'); END");
        vm.setDefaultRestSeconds(9);
        callbacks.remove().run(); // The rollback read is now queued.
        vm.invalidRestDraft();
        drain();
        assertNull(vm.failures(SettingsViewModel.Field.REST).getValue());
        vm.setDefaultRestSeconds(9);
        drain();
        assertEquals(90, vm.failures(SettingsViewModel.Field.REST).getValue().peek().stored().defaultRestSeconds());
        vm.invalidRestDraft();
        assertNull(vm.failures(SettingsViewModel.Field.REST).getValue());
    }

    @Test public void latestFailureReportsTheStoredUnit() {
        vm.setWeightUnit(WeightUnit.POUND);
        drain();
        SettingsViewModel.Failure failure = vm.failures(SettingsViewModel.Field.UNIT).getValue().peek();
        assertEquals(SettingsViewModel.Field.UNIT, failure.field());
        assertEquals(WeightUnit.KILOGRAM, failure.stored().weightUnit());
    }
}
