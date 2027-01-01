package io.github.thiagojosetj.gym.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;

import org.junit.Rule;
import org.junit.Test;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

import io.github.thiagojosetj.gym.ui.settings.UpdatesViewModel.Phase;
import io.github.thiagojosetj.gym.update.UpdateRelease;

/** Queue every asynchronous operation explicitly. No connection, package installer or timers. */
public class UpdatesViewModelTest {
    @Rule public final InstantTaskExecutorRule immediate = new InstantTaskExecutorRule();
    private final Queue worker = new Queue();
    private final Fake source = new Fake();
    private final UpdatesViewModel model = new UpdatesViewModel(19, source, worker);

    @Test public void openingTheScreenDoesNothingAndAReadFailureCanBeRetried() {
        assertEquals(Phase.IDLE, state().phase());
        assertTrue(worker.tasks.isEmpty());
        source.offline = true;
        model.check();
        model.check();
        model.install(null);
        assertEquals(1, worker.tasks.size());
        assertTrue(state().busy());
        worker.next();
        assertEquals(Phase.CHECK_FAILED, state().phase());
        assertNull(state().release());
        assertEquals(0, source.installs);
        source.offline = false;
        check(20);
        assertEquals(Phase.AVAILABLE, state().phase());
        assertEquals(20, state().release().code());
        assertFalse(state().busy());
    }

    @Test public void currentOrOlderReleasesNeverReachTheInstaller() {
        for (int code : new int[] {19, 18}) {
            check(code);
            assertEquals(Phase.CURRENT, state().phase());
            assertNull(state().release());
            model.install(null);
            assertTrue(worker.tasks.isEmpty());
        }
        assertEquals(0, source.installs);
    }

    @Test public void failedOrDeferredInstallsKeepTheirVersionForAnExplicitRetry() {
        check(20);
        source.workout = true;
        model.install(null);
        worker.next();
        assertEquals(Phase.ACTIVE_WORKOUT, state().phase());
        source.workout = false;
        source.reject = true;
        model.install(null);
        worker.next();
        assertEquals(Phase.INSTALL_FAILED, state().phase());
        assertEquals(20, state().release().code());
        source.reject = false;
        model.install(null);
        model.check();
        model.install(null);
        assertEquals(Phase.DOWNLOADING, state().phase());
        assertEquals(1, worker.tasks.size());
        worker.next();
        assertEquals(Phase.SUBMITTED, state().phase());
        assertNull(state().release());
        model.install(null);
        assertTrue(worker.tasks.isEmpty());
        assertEquals(3, source.installs);
    }

    @Test public void leavingTheScreenDropsQueuedWorkAndRejectsLateClicks() {
        check(20);
        model.install(null);
        model.onCleared();
        model.check();
        model.install(null);
        assertTrue(worker.isShutdown());
        assertTrue(worker.tasks.isEmpty());
        assertEquals(0, source.installs);
    }

    private void check(int code) {
        source.code = code;
        model.check();
        worker.next();
    }

    private UpdatesViewModel.State state() {
        return model.state().getValue();
    }

    private static final class Fake implements UpdatesViewModel.Source {
        int code;
        int installs;
        boolean offline;
        boolean workout;
        boolean reject;
        @Override public UpdateRelease latest() throws IOException {
            if (offline) throw new IOException();
            return new UpdateRelease("0.10." + (code - 11), code, 100, "unused", "unused");
        }
        @Override public boolean submit(WeakReference<Activity> caller, UpdateRelease release)
                throws IOException {
            installs++;
            assertEquals(code, release.code());
            if (reject) throw new IOException();
            return !workout;
        }
    }

    private static final class Queue extends AbstractExecutorService {
        private final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        private boolean stopped;
        void next() { tasks.remove().run(); }
        @Override public void execute(Runnable task) {
            assertFalse(stopped);
            tasks.add(task);
        }
        @Override public void shutdown() { stopped = true; }
        @Override public List<Runnable> shutdownNow() {
            tasks.clear();
            stopped = true;
            return Collections.emptyList();
        }
        @Override public boolean isShutdown() { return stopped; }
        @Override public boolean isTerminated() { return stopped; }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return stopped; }
    }
}
