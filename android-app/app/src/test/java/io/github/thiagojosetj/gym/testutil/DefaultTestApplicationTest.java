package io.github.thiagojosetj.gym.testutil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;

@RunWith(AndroidJUnit4.class)
public class DefaultTestApplicationTest {

    @Test
    public void testsWithoutAnApplicationOverrideDoNotOpenTheProductionDatabase() {
        Application app = ApplicationProvider.getApplicationContext();
        assertEquals(Application.class, app.getClass());
        assertFalse(app.getDatabasePath("gym.db").exists());
    }

    @Test
    @Config(application = TestGymApplication.class)
    public void explicitAppDisposesItsOwnDatabaseAndStopsRefreshesAtTermination() {
        TestGymApplication app = ApplicationProvider.getApplicationContext();
        assertTrue(app.container().database.isOpen());
        // Robolectric also calls onTerminate during its own teardown. This must be idempotent.
        app.onTerminate();
        assertFalse(app.container().database.isOpen());
        app.routineReminders().refresh();
        app.routineReminders().start();
        assertFalse(app.container().database.isOpen());
    }
}
